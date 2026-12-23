#include <jni.h>
#include <fstream>
#include <dirent.h>
#include <thread>
#include "llama.h"
#include "mtmd.h"
#include "mtmd-helper.h"
#include <atomic>
#include <memory>
#include <string>
#include <vector>
#include <algorithm>

// Access to the engine is serialized by Engine.java. Only cancellation is concurrent.
static std::atomic_bool stopped(false);
static llama_model *model = nullptr;
static mtmd_context *vision = nullptr;
static llama_context *ctx = nullptr;
static bool initialized = false;
static constexpr int batch = 128;
static std::string loaded;
static void release() {
    loaded.clear();
    if (ctx) llama_free(ctx);
    if (vision) mtmd_free(vision);
    if (model) llama_model_free(model);
    ctx = nullptr;
    vision = nullptr;
    model = nullptr;
}
static int threads() { return std::clamp((int)std::thread::hardware_concurrency(),1,4); }
static bool aborted(void *) { return stopped.load(); }

static void load(const std::string &dir) {
    if (!initialized) {
        auto silent = [](ggml_log_level, const char *, void *) {};
        llama_log_set(silent,nullptr);
        mtmd_helper_log_set(silent,nullptr);
        llama_backend_init();
        initialized = true;
    }
    auto mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    std::string file=dir+"/model.gguf";
    if(!std::ifstream(file).good()) file=dir+"/Qwen3.5-0.8B-Q4_K_M.gguf";
    if (!std::ifstream(file).good()) {
        // llama.cpp derives all remaining filenames from the first shard.
        std::unique_ptr<DIR,decltype(&closedir)> entries(opendir(dir.c_str()),closedir);
        if (!entries) return;
        while (auto entry = readdir(entries.get())) {
            std::string name(entry->d_name);
            if (name.rfind("model-00001-of-",0)==0 && name.size()==25 && name.substr(20)==".gguf") {
                file=dir+"/"+name;
                break;
            }
        }
    }
    model = llama_model_load_from_file(file.c_str(),mp);
    if (!model) return;
    auto cp = llama_context_default_params();
    cp.n_ctx = 3072;
    cp.n_batch = cp.n_ubatch = batch;
    cp.n_threads = cp.n_threads_batch = threads();
    cp.abort_callback = aborted;
    cp.n_ctx=std::min(cp.n_ctx, (uint32_t)llama_model_n_ctx_train(model));
    ctx = llama_init_from_model(model,cp);
    loaded=dir;
}

static bool loadVision(const std::string &dir) {
    if (vision) return true;
    auto vp = mtmd_context_params_default();
    vp.use_gpu = false;
    vp.n_threads = threads();
    vp.warmup = false;
    vp.image_max_tokens = 384;
    vision = mtmd_init_from_file((dir+"/mmproj-F16.gguf").c_str(), model, vp);
    return vision != nullptr;

}

#define JNI_FN(name) extern "C" JNIEXPORT void JNICALL Java_app_genrix_offline_Engine_##name(JNIEnv *, jclass)
JNI_FN(cancel) { stopped = true; }
JNI_FN(reset) { stopped = false; }
JNI_FN(unload) { release(); }

extern "C" JNIEXPORT jint JNICALL Java_app_genrix_offline_Engine_generate(
    JNIEnv *env, jclass, jstring dir, jbyteArray prompt, jbyteArray rgb, jint w, jint h, jobject out) {
    try {
        {
            const char *path = env->GetStringUTFChars(dir, nullptr);
            if (!path) return -1;
            std::string folder(path);
            env->ReleaseStringUTFChars(dir,path);
            if(loaded!=folder || !ctx) {
                release();
                load(folder);
            }
            if (!ctx) { release(); return -1; }
        }
        if (stopped) return 1;
        llama_memory_clear(llama_get_memory(ctx),true);
        std::string p(env->GetArrayLength(prompt),' ');
        env->GetByteArrayRegion(prompt,0,p.size(),reinterpret_cast<jbyte*>(p.data()));
        // Custom text models pass NUL-separated turns. Apply a supported
        // template from GGUF metadata, without evaluating arbitrary Jinja.
        if (!p.empty() && p.front()=='\0') {
            std::vector<llama_chat_message> chat;
            size_t offset=1;
            while(offset<p.size()){
                const char *role=chat.empty()?"system":(chat.size()%2?"user":"assistant");
                chat.push_back({role,p.c_str()+offset});
                auto next=p.find('\0',offset);
                if(next==std::string::npos) break;
                offset=next+1;
            }
            const char *tmpl=llama_model_chat_template(model,nullptr);
            if (!tmpl || chat.size()<2) return -5;
            std::vector<char> buffer(3*p.size()+2048);
            int n=llama_chat_apply_template(tmpl,chat.data(),chat.size(),true,buffer.data(),buffer.size());
            if(n<=0 || n>(int)buffer.size()) return -5;
            p.assign(buffer.data(),n);
        }
        int room;
        llama_pos pos=0;
        auto vocab = llama_model_get_vocab(model);
        if (!rgb) {
            // Text never starts the vision encoder.
            std::vector<llama_token> tokens(llama_n_ctx(ctx));
            int n=llama_tokenize(vocab,p.data(),p.size(),tokens.data(),tokens.size(),true,true);
            room=int(tokens.size())-n-8;
            if(n<0 || room<128) return -3;
            if(!n) return -4;
            std::unique_ptr<llama_batch_ext,decltype(&llama_batch_ext_free)> pre(
                llama_batch_ext_init(ctx),llama_batch_ext_free);
            while(pos<n) {
                if(stopped) return 1;
                llama_batch_ext_clear(pre.get());
                auto end=std::min(pos+batch,n);
                for(;pos<end;pos++) {
                    int i=llama_batch_ext_add_token(pre.get(),0,tokens[pos]);
                    if(i<0 || !llama_batch_ext_set_pos(pre.get(),i,&pos)
                       || !llama_batch_ext_set_output_logits(pre.get(),i,pos==n-1)) return -4;
                }
                if(llama_process(ctx,LLAMA_PROCESS_TYPE_DECODE,pre.get())) return stopped?1:-4;
            }
        } else {
            if(!loadVision(loaded)) return -2;
            mtmd_input_text text{p.data(),p.size(),true,true};
            std::unique_ptr<mtmd_bitmap,decltype(&mtmd_bitmap_free)> bitmap(nullptr,mtmd_bitmap_free);
            std::vector<unsigned char> pix;
            if (rgb) {
                if (w<1 || h<1 || w>1024 || h>1024 || env->GetArrayLength(rgb)!=w*h*3) return -2;
                pix.resize(w*h*3);
                env->GetByteArrayRegion(rgb,0,pix.size(),reinterpret_cast<jbyte*>(pix.data()));
                bitmap.reset(mtmd_bitmap_init(w,h,pix.data()));
                if (!bitmap) return -2;
            }
            auto ptr = bitmap.get();
            std::unique_ptr<mtmd_input_chunks,decltype(&mtmd_input_chunks_free)> chunks(
                mtmd_input_chunks_init(),mtmd_input_chunks_free);
            if (mtmd_tokenize(vision,chunks.get(),&text,ptr ? &ptr : nullptr,ptr ? 1 : 0)) return -2;
            room = int(llama_n_ctx(ctx)) - int(mtmd_helper_get_n_tokens(chunks.get())) - 8;
            if (room < 128) return -3;

            if (mtmd_helper_eval_chunks(vision,ctx,chunks.get(),0,0,batch,true,&pos)) return stopped ? 1 : -4;
        }
        auto method = env->GetMethodID(env->GetObjectClass(out),"update","([B)V");
        if (!method) return -4;
        std::unique_ptr<llama_sampler,decltype(&llama_sampler_free)> sampler(
            llama_sampler_chain_init(llama_sampler_chain_default_params()),llama_sampler_free);
        llama_sampler_chain_add(sampler.get(),llama_sampler_init_penalties(llama_vocab_n_tokens(llama_model_get_vocab(model)),96,1.08f,0.0f,0.0f));
        llama_sampler_chain_add(sampler.get(),llama_sampler_init_top_k(20));
        llama_sampler_chain_add(sampler.get(),llama_sampler_init_top_p(0.85f,1));
        llama_sampler_chain_add(sampler.get(),llama_sampler_init_temp(0.55f));
        llama_sampler_chain_add(sampler.get(),llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
        std::unique_ptr<llama_batch_ext,decltype(&llama_batch_ext_free)> b(
            llama_batch_ext_init(ctx),llama_batch_ext_free);
        std::string answer;
        for (int n=0;n<std::min(room,512);n++) {
            if (stopped) return 1;
            auto id = llama_sampler_sample(sampler.get(),ctx,-1);
            if (llama_vocab_is_eog(vocab,id)) return 0;
            char buf[1024];
            int size = llama_token_to_piece(vocab,id,buf,sizeof(buf),0,false);
            if (size<0) return -4;
            answer.append(buf,size);
            auto bytes = env->NewByteArray(answer.size());
            if (!bytes) return -4;
            env->SetByteArrayRegion(bytes,0,answer.size(),reinterpret_cast<const jbyte*>(answer.data()));
            env->CallVoidMethod(out,method,bytes);
            env->DeleteLocalRef(bytes);
            if (env->ExceptionCheck()) return -4;
            llama_batch_ext_clear(b.get());
            int i=llama_batch_ext_add_token(b.get(),0,id);
            if (i<0 || !llama_batch_ext_set_pos(b.get(),i,&pos) ||
                !llama_batch_ext_set_output_logits(b.get(),i,true)) return -4;
            pos++;
            if (llama_process(ctx,LLAMA_PROCESS_TYPE_DECODE,b.get())) return stopped ? 1 : -4;
        }
        return 2;
    } catch (...) { release(); return -1; }
}
