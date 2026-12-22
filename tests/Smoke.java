import app.genrix.offline.Engine;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

class Smoke {
    static void run(String path,String question,byte[] rgb,boolean cancel) {
        Engine.reset();
        String prompt = "<|im_start|>system\nYou are Genrix, a helpful assistant. Give brief, accurate answers.<|im_end|>\n<|im_start|>user\n"
            + (rgb==null ? "" : "<__media__>\n") + question + "<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n";
        String[] answer = {""};
        int code=Engine.generate(path,prompt.getBytes(StandardCharsets.UTF_8),rgb,256,256,
          bytes -> {answer[0]=new String(bytes,StandardCharsets.UTF_8); if(cancel) Engine.cancel();});
        System.out.println(question+" => "+code+" "+answer[0]);
        if(code!=(cancel ? 1:0) || answer[0].isBlank()) throw new AssertionError("Failed inference");
    }
    public static void main(String[] args) {
        run(args[0],"What is 2 + 3? Reply with the number only.",null,false);
        run(args[0],"Count to 100",null,true);
        byte[] image=new byte[256*256*3];
        for(int i=0;i<image.length;i+=3) image[i]=(byte)255;
        run(args[0],"What color is this picture? Respond in one word.",image,false);
        for(int i=0;i<image.length;i+=3) {image[i]=0;image[i+2]=(byte)255;}
        run(args[0],"What color is this picture? Respond in one word.",image,false);
        Engine.unload();
    }
}
