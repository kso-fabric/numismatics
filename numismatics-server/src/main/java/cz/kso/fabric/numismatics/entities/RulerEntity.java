package cz.kso.fabric.numismatics.entities;

import cz.kso.fabric.common.api.Named;
import cz.kso.fabric.common.api.StorageDirectoryAware;
import cz.kso.fabric.common.api.Timestamped;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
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
public class RulerEntity implements Timestamped<Instant>, Named, StorageDirectoryAware {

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

    @Column(name = "storage_directory_id", unique = true)
    private UUID storageDirectoryId;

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
