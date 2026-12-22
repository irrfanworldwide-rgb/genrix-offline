package app.genrix.offline;
import java.io.*;
import java.nio.file.*;

public class PackTest {
    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory("genrix-test");
        ModelPack pack=new ModelPack(dir.toFile());
        if(pack.ready() || pack.progress()!=0) throw new AssertionError();
        pack.pause=true;
        try { pack.install((n,v)->{}); throw new AssertionError(); }
        catch(InterruptedIOException expected) {}
        pack.pause=false;
        try {
            for(String name: ModelPack.FILES)
                Files.copy(Paths.get(args[0],name),dir.resolve(name+".part"));
            if(pack.ready() || pack.progress()!=ModelPack.TOTAL) throw new AssertionError();
            pack.install((n,v)->{});
            if(!pack.ready()) throw new AssertionError();
            System.out.println("Verified both real model hashes and promoted complete partial files.");
            Path corrupted=dir.resolve(ModelPack.FILES[1]+".part");
            Files.move(dir.resolve(ModelPack.FILES[1]),corrupted);
            try(RandomAccessFile f=new RandomAccessFile(corrupted.toFile(),"rw")) {f.writeByte(0);}
            try {pack.install((n,v)->{});throw new AssertionError();}
            catch(IOException e) {if(!e.getMessage().contains("verification")) throw e;}
            if(pack.ready() || Files.exists(corrupted)) throw new AssertionError();
            System.out.println("Corrupted projector rejected.");
        } finally {pack.remove(); Files.delete(dir);}
    }
}
