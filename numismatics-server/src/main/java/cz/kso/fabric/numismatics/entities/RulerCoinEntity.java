package cz.kso.fabric.numismatics.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "ruler_coin")
@Getter
@Setter
public class RulerCoinEntity {

    @EmbeddedId
    private RulerCoinId id = new RulerCoinId();

    @MapsId("coinId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "coin_id", nullable = false)
    private CoinEntity coin;

    @MapsId("rulerId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ruler_id", nullable = false)
    private RulerEntity ruler;

    @Column(name = "life_span_override")
    private String lifeSpanOverride;

    @Column(name = "reign_override")
    private String reignOverride;

    @Column(name = "monetary_reform_override")
    private String monetaryReformOverride;
}
