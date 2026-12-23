package app.genrix.offline;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;

public final class ModelPack {
    static final String ROOT = "https://huggingface.co/unsloth/Qwen3.5-0.8B-GGUF/resolve/6ab461498e2023f6e3c1baea90a8f0fe38ab64d0/";
    static final String[] FILES = {"Qwen3.5-0.8B-Q4_K_M.gguf", "mmproj-F16.gguf"};
    static final long[] SIZE = {532517120L, 204987232L};
    static final String[] HASH = {
        "bd258782e35f7f458f8aced1adc053e6e92e89bc735ba3be89d38a06121dc517",
        "56e4c6cfe73b0c82e3e82bc518d7591997e61d81f723fc41a586f4fa69ea2453"
    };
    public static final long TOTAL = SIZE[0]+SIZE[1];
    public final File dir;
    public volatile boolean pause;
    private final String root;
    private final String[] remote, names, hashes;
    private final long[] sizes;
    private final long total;
    public ModelPack(File dir) { this(dir,ROOT,FILES,SIZE,HASH,true); }
    public ModelPack(File dir,String root,String[] remote,long[] sizes,String[] hashes,boolean legacy) {
        this.dir=dir;
        this.root=root;
        this.remote=remote;
        this.names=legacy ? FILES : new String[remote.length];
        int parts=remote.length-(remote[remote.length-1].equalsIgnoreCase("mmproj-F16.gguf")?1:0);
        if(!legacy) {
            for(int i=0;i<parts;i++) names[i]=parts==1?"model.gguf":
                String.format(Locale.US,"model-%05d-of-%05d.gguf",i+1,parts);
            if(parts<remote.length) names[parts]="mmproj-F16.gguf";
        }
        this.sizes=sizes;
        this.hashes=hashes;
        long sum=0; for(long n:sizes) sum=Math.addExact(sum,n);
        this.total=sum;
    }
    private File file(int i) { return new File(dir,names[i]); }
    private File part(int i) { return new File(dir,names[i]+".part"); }
    public boolean ready() { for(int i=0;i<sizes.length;i++) if(file(i).length()!=sizes[i]) return false;
        return true; }
    public long progress() {
        long n=0;
        for(int i=0;i<sizes.length;i++) n+=file(i).length()==sizes[i]?sizes[i]:Math.min(part(i).length(),sizes[i]);
        return n;
    }
    public void remove() throws IOException {
        for(int i=0;i<sizes.length;i++) for(File f:new File[]{file(i),part(i)})
            if(f.exists() && !f.delete()) throw new IOException("Could not remove local model.");
    }
    public interface Notify { void status(long bytes, boolean checking); }
    private void checkPause() throws InterruptedIOException {
        if(pause || Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Paused");
    }
    private HttpsURLConnection open(int i,long offset) throws IOException {
        URL url=new URL(root+remote[i]);
        for(int hop=0;hop<7;hop++) {
            String host=url.getHost().toLowerCase(Locale.US);
            if(!url.getProtocol().equals("https") || !(host.equals("huggingface.co") ||
                    host.endsWith(".huggingface.co") || host.endsWith(".hf.co"))) throw new IOException("Unsafe redirect.");
            HttpsURLConnection conn=(HttpsURLConnection)url.openConnection();
            conn.setRequestProperty("User-Agent","Genrix-Android/0.5");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Accept-Encoding","identity");
            if(offset>0) conn.setRequestProperty("Range","bytes="+offset+"-");
            int status=conn.getResponseCode();
            if(status==200 || status==206) return conn;
            String next=conn.getHeaderField("Location");
            conn.disconnect();
            if(status<300 || status>=400 || next==null)
                throw new IOException("Model host returned HTTP "+status+". Tap resume to retry.");
            url=new URL(url,next);
        }
        throw new IOException("Too many redirects.");
    }
    private boolean verify(File input,int i) throws Exception {
        if(input.length()!=sizes[i]) return false;
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        try(InputStream s=new FileInputStream(input)) {
            byte[] buffer=new byte[131072];
            int n;
            while((n=s.read(buffer))!=-1) {checkPause();d.update(buffer,0,n);}
        }
        StringBuilder hex=new StringBuilder();
        for(byte b:d.digest()) hex.append(String.format(Locale.US,"%02x",b&255));
        return hex.toString().equals(hashes[i]);
    }
    public void install(Notify callback) throws Exception {
        if(!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot open model storage.");
        if(dir.getUsableSpace()<total-progress()+64000000L)
            throw new IOException("Free more storage before resuming this model.");
        byte[] buffer=new byte[131072];
        for(int i=0;i<sizes.length;i++) {
            checkPause();
            if(file(i).length()==sizes[i]) continue;
            File p=part(i);
            if(p.length()>sizes[i] && !p.delete()) throw new IOException("Could not reset download.");
            long offset=p.length();
            if(offset<sizes[i]) {
                HttpsURLConnection conn=open(i,offset);
                try {
                    if(conn.getResponseCode()==200) offset=0;
                    else {
                        String range=conn.getHeaderField("Content-Range");
                        if(range==null || !range.startsWith("bytes "+offset+"-"))
                            throw new IOException("Unexpected file range. Retry.");
                    }
                    try(InputStream in=conn.getInputStream(); FileOutputStream out=new FileOutputStream(p,offset>0)) {
                        long last=0;
                        int n;
                        while((n=in.read(buffer))!=-1) {
                            checkPause();
                            if(offset+n>sizes[i]) throw new IOException("Unexpected model size.");
                            out.write(buffer,0,n);
                            offset+=n;
                            long now=System.nanoTime();
                            if(now-last>180000000L) {callback.status(progress(),false); last=now;}
                        }
                        out.getFD().sync();
                    }
                } finally { conn.disconnect(); }
            }
            checkPause();
            if(p.length()!=sizes[i]) throw new IOException("Download interrupted. Tap resume.");
            callback.status(progress(),true);
            if(!verify(p,i)) {
                p.delete();
                throw new IOException("File verification failed. Retry the download.");
            }
            if(!p.renameTo(file(i))) throw new IOException("Could not save the model.");
        }
    }
}
