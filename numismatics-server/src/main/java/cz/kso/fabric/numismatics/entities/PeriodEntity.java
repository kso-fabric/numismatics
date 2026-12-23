package cz.kso.fabric.numismatics.entities;

import cz.kso.fabric.common.api.Identifiable;
import cz.kso.fabric.common.api.Named;
import cz.kso.fabric.common.api.Timestamped;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "period")
@Getter
@Setter
public class PeriodEntity implements Identifiable<UUID>, Timestamped<Instant>, Named {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "short_name")
    private String shortName;

    @Column(name = "default_mint")
    private String defaultMint;

    @Column(name = "default_metal")
    private String defaultMetal;

    // References a membership in period_ruler, enforced by the database.
    @Column(name = "default_ruler")
    private UUID defaultRulerId;

    @Column(name = "default_nominal")
    private String defaultNominal;

    @Column(name = "\"order\"", nullable = false)
    private long order;

    @Column(name = "legacy_key")
    private String legacyKey;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
