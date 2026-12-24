package cz.kso.fabric.numismatics.entities;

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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "coin")
@Getter
@Setter
public class CoinEntity implements Timestamped<Instant>, StorageDirectoryAware {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "denomination", nullable = false)
    private String denomination;

    @Column(name = "fraction")
    private String fraction;

    @Column(name = "mint_year")
    private String mintYear;

    @Column(name = "mint")
    private String mint;

    @Column(name = "mint_master")
    private String mintMaster;

    @Column(name = "mint_mark")
    private String mintMark;

    @Column(name = "catalog_reference")
    private String catalogReference;

    @Column(name = "condition")
    private String condition;

    @Column(name = "defect_description")
    private String defectDescription;

    @Column(name = "metal", nullable = false)
    private String metal;

    @Column(name = "prescribed_fineness")
    private String prescribedFineness;

    @Column(name = "weight")
    private BigDecimal weight;

    @Column(name = "average_weight")
    private BigDecimal averageWeight;

    @Column(name = "diameter")
    private BigDecimal diameter;

    @Column(name = "average_diameter")
    private BigDecimal averageDiameter;

    @Column(name = "purchase_price")
    private BigDecimal purchasePrice;

    @Column(name = "purchase_source")
    private String purchaseSource;

    @Column(name = "quantity", nullable = false)
    private long quantity;

    @Column(name = "notes")
    private String notes;

    @Column(name = "storage_directory_id", unique = true)
    private UUID storageDirectoryId;

    @Column(name = "photo_file_id")
    private UUID photoFileId;

    @Column(name = "mint_mark_file_id")
    private UUID mintMarkFileId;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "period_coin",
            joinColumns = @JoinColumn(name = "coin_id", nullable = false),
            inverseJoinColumns = @JoinColumn(name = "period_id", nullable = false)
    )
    private Set<PeriodEntity> periods = new HashSet<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "ruler_coin",
            joinColumns = @JoinColumn(name = "coin_id", nullable = false),
            inverseJoinColumns = @JoinColumn(name = "ruler_id", nullable = false)
    )
    private Set<RulerEntity> rulers = new HashSet<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
