package be.store.scheduler.employee;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class SkillForm {

    @NotBlank(message = "{validation.required}")
    @Size(max = 80, message = "{validation.tooLong}")
    private String label = "";

    @Size(max = 30, message = "{validation.tooLong}")
    private String shortLabel = "";

    @Pattern(regexp = "^\\S{0,2}$", message = "{validation.skill.letter}")
    private String letter = "";

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public String getShortLabel() {
        return shortLabel;
    }

    public void setShortLabel(String shortLabel) {
        this.shortLabel = shortLabel;
    }

    public String getLetter() {
        return letter;
    }

    public void setLetter(String letter) {
        this.letter = letter;
    }
}
