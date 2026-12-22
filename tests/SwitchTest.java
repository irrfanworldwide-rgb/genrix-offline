import app.genrix.offline.Engine;
import java.nio.charset.StandardCharsets;

public class SwitchTest {
    static void ask(String path, boolean qwen) {
        Engine.reset();
        String prompt=qwen?"<|im_start|>system\nYou are Genrix, be concise.<|im_end|>\n<|im_start|>user\nWhat is the capital of France? Answer in one word.<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n":
            "\0You are Genrix, be concise.\0What is the capital of France? Answer in one word.";
        String[] answer={""};
        int result=Engine.generate(path,prompt.getBytes(StandardCharsets.UTF_8),null,0,0,
            b->{answer[0]=new String(b,StandardCharsets.UTF_8);if(answer[0].length()>120)Engine.cancel();});
        System.out.println(path+" "+result+" "+answer[0]);
        if(result<0 || answer[0].isBlank()) throw new AssertionError("Model did not generate text");
    }
    public static void main(String[] args) {
        ask(args[0],false);ask(args[1],true);ask(args[0],false);
        Engine.unload();
    }
}
