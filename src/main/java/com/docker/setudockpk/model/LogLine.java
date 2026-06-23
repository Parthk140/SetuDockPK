package com.docker.setudockpk.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LogLine {
    private String containerId;
    private String raw;      // The unparsed line (always present)
    private String stdout;   // Parsed stdout (if structure is detected)
    private String stderr;   // Parsed stderr (if structure is detected)
    private Boolean isStdout;
    private Long timestamp;  // Unix millis (optional)
    private String level;    // INFO, ERROR, etc. (optional)
    private String source;   // file, hostname, etc. (optional)
    private String module;   // Optional: class, component
    private Object json;     // If parsed as valid JSON, the parsed object

    // For structured logs (like JSON), populate json and parsed fields.
    // For plain text, populate raw only.
}
