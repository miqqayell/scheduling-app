package be.store.scheduler.employee;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "skill")
public class Skill {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false, length = 80)
    private String label;

    @Column(name = "short_label", nullable = false, length = 30)
    private String shortLabel;

    @Column(nullable = false, length = 2)
    private String letter;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Skill() {
    }

    public Skill(String code, String label, String shortLabel, String letter) {
        this.code = code;
        this.label = label;
        this.shortLabel = shortLabel;
        this.letter = letter;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public String getShortLabel() {
        return shortLabel;
    }

    public String getLetter() {
        return letter;
    }
}
