package com.empuci.school_mgt_system.modules.student.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@JsonIgnoreProperties(ignoreUnknown = true)
@Data
public class AdmissionConfig {
    private boolean enabled = true;
    private String format = "{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}";

    @JsonProperty("prefix")
    @JsonAlias({"admissionNumberPrefix"})
    private String admissionNumberPrefix = "SCH";

    @JsonProperty("separator")
    @JsonAlias({"admissionNumberSeparator"})
    private String admissionNumberSeparator = "-";

    private int paddingLength = 4;
    private int currentSequenceCounter = 1;
    private String sequenceReset = "YEARLY";

    // The year the counter last ran in. Lets YEARLY reset work. 0 means "never recorded".
    private int lastSequenceYear = 0;
}