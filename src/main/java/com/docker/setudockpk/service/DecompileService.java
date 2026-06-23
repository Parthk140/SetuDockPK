package com.docker.setudockpk.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.benf.cfr.reader.api.CfrDriver;
import org.benf.cfr.reader.api.OutputSinkFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.Base64;

@Service
@RequiredArgsConstructor
@Slf4j
public class DecompileService {

    private static final long MAX_CLASS_BYTES = 5L * 1024L * 1024L;

    private final FileExplorerService fileExplorerService;
    private final DockerApiService dockerApiService;

    public record DecompileResult(
            boolean success,
            String path,
            String content,
            String mode,
            String message
    ) {}

    public DecompileResult decompile(String containerId, String path) {
        if (path == null || path.isBlank()) {
            return new DecompileResult(false, path, "", "", "Path is required");
        }
        if (!dockerApiService.isDockerReady()) {
            return new DecompileResult(false, path, "", "", "Docker not ready");
        }

        try {
            fileExplorerService.initializeDockerAfterSetup();
            String lower = path.toLowerCase(Locale.ROOT);

            if (isReadableSource(lower)) {
                String content = fileExplorerService.readFile(containerId, path);
                return new DecompileResult(true, path, content, "source", "");
            }

            if (lower.endsWith(".class")) {
                long size = fileExplorerService.getFileSize(containerId, path);
                if (size > MAX_CLASS_BYTES) {
                    return new DecompileResult(false, path, "", "", "Class file too large to decompile");
                }

                String base64 = fileExplorerService.readBinaryFileBase64(containerId, path);
                if (base64 == null || base64.isBlank()) {
                    return new DecompileResult(false, path, "", "", "Failed to read class file");
                }

                byte[] bytes = Base64.getDecoder().decode(base64);
                String classFileName = Path.of(path).getFileName().toString();
                String content = decompileClassBytes(bytes, classFileName);
                return new DecompileResult(true, path, content, "decompiled", "");
            }

            return new DecompileResult(false, path, "", "", "Unsupported file type for decompile");
        } catch (Exception e) {
            log.warn("Decompile failed for {}: {}", path, e.getMessage());
            return new DecompileResult(false, path, "", "", "Decompile failed: " + e.getMessage());
        }
    }

    private boolean isReadableSource(String lowerPath) {
        return lowerPath.endsWith(".java") ||
                lowerPath.endsWith(".kt") ||
                lowerPath.endsWith(".groovy") ||
                lowerPath.endsWith(".scala") ||
                lowerPath.endsWith(".js") ||
                lowerPath.endsWith(".ts") ||
                lowerPath.endsWith(".py") ||
                lowerPath.endsWith(".go") ||
                lowerPath.endsWith(".rb") ||
                lowerPath.endsWith(".php") ||
                lowerPath.endsWith(".cs") ||
                lowerPath.endsWith(".cpp") ||
                lowerPath.endsWith(".c") ||
                lowerPath.endsWith(".hpp") ||
                lowerPath.endsWith(".h");
    }

    private String decompileClassBytes(byte[] bytes, String classFileName) throws IOException {
        Path tempDir = Files.createTempDirectory("setudock-decompile");
        Path classFile = tempDir.resolve(classFileName);
        Files.write(classFile, bytes);

        StringBuilder output = new StringBuilder();
        OutputSinkFactory sinkFactory = new OutputSinkFactory() {
            @Override
            public List<SinkClass> getSupportedSinks(SinkType sinkType, Collection<SinkClass> supported) {
                if (sinkType == SinkType.JAVA || sinkType == SinkType.EXCEPTION) {
                    return List.of(SinkClass.STRING);
                }
                return List.of();
            }

            @Override
            public <T> Sink<T> getSink(SinkType sinkType, SinkClass sinkClass) {
                if (sinkClass != SinkClass.STRING) {
                    return null;
                }
                return t -> {
                    if (t != null) {
                        output.append(t.toString());
                        if (!output.toString().endsWith("\n")) {
                            output.append("\n");
                        }
                    }
                };
            }
        };

        Map<String, String> options = new HashMap<>();
        options.put("hideutf", "true");
        options.put("decodestringswitch", "true");
        options.put("comments", "false");

        try {
            CfrDriver driver = new CfrDriver.Builder()
                    .withOutputSink(sinkFactory)
                    .withOptions(options)
                    .build();
            driver.analyse(List.of(classFile.toString()));
        } finally {
            try {
                Files.deleteIfExists(classFile);
                Files.deleteIfExists(tempDir);
            } catch (IOException ignored) {
            }
        }

        String result = output.toString().trim();
        if (result.isEmpty()) {
            return "// Decompiler produced no output.";
        }
        return result;
    }
}
