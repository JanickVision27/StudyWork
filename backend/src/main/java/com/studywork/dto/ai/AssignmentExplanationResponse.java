package com.studywork.dto.ai;

import java.util.ArrayList;
import java.util.List;

/**
 * Structured assignment explanation (STEP 17) — parsed from the Gemini JSON
 * response. Missing list fields default to empty (never null) so clients
 * always get the full contract shape.
 */
public class AssignmentExplanationResponse {

    private String simpleExplanation;
    private String mainObjective;
    private List<String> importantRequirements = new ArrayList<>();
    private List<String> expectedDeliverables = new ArrayList<>();
    private List<String> importantConstraints = new ArrayList<>();
    private String suggestedApproach;
    private List<String> potentiallyConfusingParts = new ArrayList<>();

    public AssignmentExplanationResponse() {
    }

    public String getSimpleExplanation() {
        return simpleExplanation;
    }

    public void setSimpleExplanation(String simpleExplanation) {
        this.simpleExplanation = simpleExplanation;
    }

    public String getMainObjective() {
        return mainObjective;
    }

    public void setMainObjective(String mainObjective) {
        this.mainObjective = mainObjective;
    }

    public List<String> getImportantRequirements() {
        return importantRequirements;
    }

    public void setImportantRequirements(List<String> importantRequirements) {
        this.importantRequirements =
                importantRequirements != null ? importantRequirements : new ArrayList<>();
    }

    public List<String> getExpectedDeliverables() {
        return expectedDeliverables;
    }

    public void setExpectedDeliverables(List<String> expectedDeliverables) {
        this.expectedDeliverables =
                expectedDeliverables != null ? expectedDeliverables : new ArrayList<>();
    }

    public List<String> getImportantConstraints() {
        return importantConstraints;
    }

    public void setImportantConstraints(List<String> importantConstraints) {
        this.importantConstraints =
                importantConstraints != null ? importantConstraints : new ArrayList<>();
    }

    public String getSuggestedApproach() {
        return suggestedApproach;
    }

    public void setSuggestedApproach(String suggestedApproach) {
        this.suggestedApproach = suggestedApproach;
    }

    public List<String> getPotentiallyConfusingParts() {
        return potentiallyConfusingParts;
    }

    public void setPotentiallyConfusingParts(List<String> potentiallyConfusingParts) {
        this.potentiallyConfusingParts =
                potentiallyConfusingParts != null ? potentiallyConfusingParts : new ArrayList<>();
    }
}
