package com.empuci.school_mgt_system.modules.student.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
@Data
public class AdmissionConfig {

    public enum CounterScope {
        GLOBAL,
        BRANCH
    }

    private boolean enabled = true;
    private String format = "{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}";

    @JsonProperty("prefix")
    @JsonAlias({"admissionNumberPrefix"})
    private String admissionNumberPrefix = "SCH";

    @JsonProperty("separator")
    @JsonAlias({"admissionNumberSeparator"})
    private String admissionNumberSeparator = "-";

    private int paddingLength = 4;
    private CounterScope counterScope = CounterScope.GLOBAL;

    // Can be Integer (GLOBAL scope) or Map<String, Integer> (BRANCH scope: branchCode -> counter)
    private Object currentSequenceCounter = 1;

    private String sequenceReset = "YEARLY";

    // Can be Integer (GLOBAL scope) or Map<String, Integer> (BRANCH scope: branchCode -> year)
    private Object lastSequenceYear = 0;

    // Helper methods for type-safe access

    public int getCounter(String branchCode) {
        if (counterScope == CounterScope.BRANCH && currentSequenceCounter instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Integer> map = (Map<String, Integer>) currentSequenceCounter;
            return map.getOrDefault(branchCode, 1);
        }
        return currentSequenceCounter instanceof Integer ? (Integer) currentSequenceCounter : 1;
    }

    public void incrementCounter(String branchCode) {
        if (counterScope == CounterScope.BRANCH && currentSequenceCounter instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Integer> map = (Map<String, Integer>) currentSequenceCounter;
            map.merge(branchCode, 1, (oldVal, newVal) -> oldVal + 1);
        } else if (currentSequenceCounter instanceof Integer) {
            currentSequenceCounter = (Integer) currentSequenceCounter + 1;
        }
    }

    public int getLastYear(String branchCode) {
        if (counterScope == CounterScope.BRANCH && lastSequenceYear instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Integer> map = (Map<String, Integer>) lastSequenceYear;
            return map.getOrDefault(branchCode, 0);
        }
        return lastSequenceYear instanceof Integer ? (Integer) lastSequenceYear : 0;
    }

    public void setLastYear(String branchCode, int year) {
        if (counterScope == CounterScope.BRANCH) {
            if (!(lastSequenceYear instanceof Map)) {
                lastSequenceYear = new java.util.HashMap<String, Integer>();
            }
            @SuppressWarnings("unchecked")
            Map<String, Integer> map = (Map<String, Integer>) lastSequenceYear;
            map.put(branchCode, year);
        } else {
            lastSequenceYear = year;
        }
    }

    public void initializeBranchCountersIfNeeded(String branchCode) {
        if (counterScope == CounterScope.BRANCH) {
            if (!(currentSequenceCounter instanceof Map)) {
                currentSequenceCounter = new java.util.HashMap<String, Integer>();
            }
            if (!(lastSequenceYear instanceof Map)) {
                lastSequenceYear = new java.util.HashMap<String, Integer>();
            }
            @SuppressWarnings("unchecked")
            Map<String, Integer> counterMap = (Map<String, Integer>) currentSequenceCounter;
            @SuppressWarnings("unchecked")
            Map<String, Integer> yearMap = (Map<String, Integer>) lastSequenceYear;
            counterMap.putIfAbsent(branchCode, 1);
            yearMap.putIfAbsent(branchCode, 0);
        }
    }
}