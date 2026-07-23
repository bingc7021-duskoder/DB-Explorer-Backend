package com.example.backend;

import com.google.genai.types.Content;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.Part;
import org.junit.jupiter.api.Test;

import java.util.Collections;

public class GenAiSdkApiVerificationTest {

    @Test
    void testTypes() {
        GenerateContentConfig config = GenerateContentConfig.builder()
                .responseMimeType("application/json")
                .temperature(0.1f)
                .systemInstruction(Content.builder().parts(Collections.singletonList(Part.fromText("System prompt"))).build())
                .build();

        System.out.println("Config created: " + config);
    }
}
