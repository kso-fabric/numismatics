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
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "ruler")
@Getter
@Setter
public class RulerEntity implements Identifiable<UUID>, Timestamped<Instant>, Named {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "life_span")
    private String lifeSpan;

    @Column(name = "reign")
    private String reign;

    @Column(name = "monetary_reform")
    private String monetaryReform;

    @Column(name = "portrait_file_id")
    private UUID portraitFileId;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "period_ruler",
            joinColumns = @JoinColumn(name = "ruler_id", nullable = false),
            inverseJoinColumns = @JoinColumn(name = "period_id", nullable = false)
    )
    private Set<PeriodEntity> periods = new HashSet<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
