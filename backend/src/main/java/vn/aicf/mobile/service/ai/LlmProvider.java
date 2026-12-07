package vn.aicf.mobile.service.ai;

import java.io.IOException;

public interface LlmProvider {

    String id();

    boolean hasKey();

    String model();

    String chat(LlmRequest request) throws IOException, InterruptedException;
}
