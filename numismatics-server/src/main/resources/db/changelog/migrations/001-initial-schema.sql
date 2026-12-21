--liquibase formatted sql

--changeset fabric:001-initial-schema dbms:postgresql

-- ============================================================================
-- Period
-- ============================================================================

CREATE TABLE public.period (
                               id              uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
                               name            text        NOT NULL,
                               short_name      text,
                               default_mint    text,
                               default_metal   text,
                               default_ruler   uuid,
                               default_nominal text,
                               "order"         bigint      NOT NULL,
                               legacy_key      text,
                               created_at      timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               updated_at      timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,

                               CONSTRAINT period_name_check
                                   CHECK (name = btrim(name) AND name <> '' AND char_length(name) <= 250),
                               CONSTRAINT period_short_name_length_check
                                   CHECK (char_length(short_name) <= 250),
                               CONSTRAINT period_default_mint_length_check
                                   CHECK (char_length(default_mint) <= 250),
                               CONSTRAINT period_default_metal_check
                                   CHECK (default_metal = btrim(default_metal)
                                       AND default_metal <> '' AND char_length(default_metal) <= 80),
                               CONSTRAINT period_default_nominal_length_check
                                   CHECK (char_length(default_nominal) <= 250),
                               CONSTRAINT period_order_check
                                   CHECK ("order" >= 0),
                               CONSTRAINT period_legacy_key_length_check
                                   CHECK (char_length(legacy_key) <= 100),
                               CONSTRAINT period_legacy_key_unique UNIQUE (legacy_key)
);

-- ============================================================================
-- Ruler
-- ============================================================================

CREATE TABLE public.ruler (
                              id              uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
                              name            text        NOT NULL,
                              life_span       text,
                              reign           text,
                              monetary_reform text,
                              portrait_file_id uuid,
                              created_at      timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
                              updated_at      timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,

                              CONSTRAINT ruler_name_check
                                  CHECK (name = btrim(name) AND name <> '' AND char_length(name) <= 250),
                              CONSTRAINT ruler_life_span_length_check
                                  CHECK (char_length(life_span) <= 1000),
                              CONSTRAINT ruler_reign_length_check
                                  CHECK (char_length(reign) <= 1000),
                              CONSTRAINT ruler_monetary_reform_length_check
                                  CHECK (char_length(monetary_reform) <= 1000)
);

-- ============================================================================
-- Period / ruler memberships
-- ============================================================================

CREATE TABLE public.period_ruler (
                                     period_id uuid NOT NULL,
                                     ruler_id  uuid NOT NULL,

                                     CONSTRAINT period_ruler_pk PRIMARY KEY (period_id, ruler_id),
                                     CONSTRAINT period_ruler_period_fk
                                         FOREIGN KEY (period_id) REFERENCES public.period (id)
                                             ON DELETE RESTRICT ON UPDATE RESTRICT,
                                     CONSTRAINT period_ruler_ruler_fk
                                         FOREIGN KEY (ruler_id) REFERENCES public.ruler (id)
                                             ON DELETE CASCADE ON UPDATE RESTRICT
);

-- A default ruler must have an explicit membership in this period.
-- Create periods and rulers, insert their memberships, then set defaults.
-- Clear or replace the default before removing its membership.
ALTER TABLE public.period
    ADD CONSTRAINT period_default_ruler_fk
        FOREIGN KEY (id, default_ruler)
            REFERENCES public.period_ruler (period_id, ruler_id)
            ON DELETE RESTRICT ON UPDATE RESTRICT;

-- ============================================================================
-- Coin
-- ============================================================================

CREATE TABLE public.coin (
                             id                        uuid        PRIMARY KEY DEFAULT gen_random_uuid(),

                             denomination              text        NOT NULL,
                             fraction                  text,
                             mint_year                 text,
                             mint                      text,
                             mint_master               text,
                             mint_mark                 text,
                             catalog_reference         text,

                             condition                 text,
                             defect_description        text,
                             metal                     text        NOT NULL,
                             prescribed_fineness       text,

                             weight                    numeric,
                             average_weight            numeric,
                             diameter                  numeric,
                             average_diameter          numeric,

                             purchase_price            numeric,
                             purchase_source           text,
                             quantity                  bigint      NOT NULL,
                             notes                     text,

                             photo_file_id             uuid,
                             mint_mark_file_id         uuid,

                             created_at                timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
                             updated_at                timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,

                             CONSTRAINT coin_denomination_check
                                 CHECK (denomination = btrim(denomination)
                                     AND denomination <> '' AND char_length(denomination) <= 250),
                             CONSTRAINT coin_fraction_length_check
                                 CHECK (char_length(fraction) <= 250),
                             CONSTRAINT coin_mint_year_length_check
                                 CHECK (char_length(mint_year) <= 250),
                             CONSTRAINT coin_mint_length_check
                                 CHECK (char_length(mint) <= 250),
                             CONSTRAINT coin_mint_master_length_check
                                 CHECK (char_length(mint_master) <= 250),
                             CONSTRAINT coin_mint_mark_length_check
                                 CHECK (char_length(mint_mark) <= 250),
                             CONSTRAINT coin_catalog_reference_length_check
                                 CHECK (char_length(catalog_reference) <= 4000),
                             CONSTRAINT coin_condition_length_check
                                 CHECK (char_length(condition) <= 250),
                             CONSTRAINT coin_defect_description_length_check
                                 CHECK (char_length(defect_description) <= 10000),
                             CONSTRAINT coin_metal_check
                                 CHECK (metal = btrim(metal) AND metal <> '' AND char_length(metal) <= 80),
                             CONSTRAINT coin_prescribed_fineness_length_check
                                 CHECK (char_length(prescribed_fineness) <= 250),

    -- NUMERIC preserves exact decimals and permits null for unknown measurements.
    -- The upper bound excludes PostgreSQL special values Infinity and NaN.
                             CONSTRAINT coin_weight_check
                                 CHECK (weight >= 0 AND weight < 'Infinity'::numeric),
    CONSTRAINT coin_average_weight_check
        CHECK (average_weight >= 0 AND average_weight < 'Infinity'::numeric),
    CONSTRAINT coin_diameter_check
        CHECK (diameter >= 0 AND diameter < 'Infinity'::numeric),
    CONSTRAINT coin_average_diameter_check
        CHECK (average_diameter >= 0 AND average_diameter < 'Infinity'::numeric),
    CONSTRAINT coin_purchase_price_check
        CHECK (purchase_price >= 0 AND purchase_price < 'Infinity'::numeric),
    CONSTRAINT coin_purchase_source_length_check
        CHECK (char_length(purchase_source) <= 1000),
    CONSTRAINT coin_quantity_check CHECK (quantity >= 0),
    CONSTRAINT coin_notes_length_check
        CHECK (char_length(notes) <= 20000)
);

-- ============================================================================
-- Coin / period and coin / ruler memberships
-- ============================================================================

CREATE TABLE public.period_coin (
                                    coin_id   uuid NOT NULL,
                                    period_id uuid NOT NULL,

                                    CONSTRAINT period_coin_pk PRIMARY KEY (coin_id, period_id),
                                    CONSTRAINT period_coin_coin_fk
                                        FOREIGN KEY (coin_id) REFERENCES public.coin (id)
                                            ON DELETE CASCADE ON UPDATE RESTRICT,
                                    CONSTRAINT period_coin_period_fk
                                        FOREIGN KEY (period_id) REFERENCES public.period (id)
                                            ON DELETE RESTRICT ON UPDATE RESTRICT
);

CREATE TABLE public.ruler_coin (
                                   coin_id                  uuid NOT NULL,
                                   ruler_id                 uuid NOT NULL,
                                   life_span_override       text,
                                   reign_override           text,
                                   monetary_reform_override text,

                                   CONSTRAINT ruler_coin_pk PRIMARY KEY (coin_id, ruler_id),
                                   CONSTRAINT ruler_coin_coin_fk
                                       FOREIGN KEY (coin_id) REFERENCES public.coin (id)
                                           ON DELETE CASCADE ON UPDATE RESTRICT,
                                   CONSTRAINT ruler_coin_ruler_fk
                                       FOREIGN KEY (ruler_id) REFERENCES public.ruler (id)
                                           ON DELETE RESTRICT ON UPDATE RESTRICT,
                                   CONSTRAINT ruler_coin_life_span_override_length_check
                                       CHECK (char_length(life_span_override) <= 1000),
                                   CONSTRAINT ruler_coin_reign_override_length_check
                                       CHECK (char_length(reign_override) <= 1000),
                                   CONSTRAINT ruler_coin_monetary_reform_override_length_check
                                       CHECK (char_length(monetary_reform_override) <= 1000)
);

-- ============================================================================
-- Indexes
-- ============================================================================

-- Case-insensitive catalogue label uniqueness, global for both entities.
CREATE UNIQUE INDEX period_name_unique_idx
    ON public.period (lower(btrim(name)));

CREATE UNIQUE INDEX ruler_name_unique_idx
    ON public.ruler (lower(btrim(name)));

-- Parent relationships, common filters and ordering.
CREATE INDEX period_order_idx
    ON public.period ("order", id);

CREATE INDEX period_default_ruler_idx
    ON public.period (default_ruler)
    WHERE default_ruler IS NOT NULL;

CREATE INDEX period_ruler_ruler_id_idx
    ON public.period_ruler (ruler_id, period_id);

CREATE INDEX period_coin_period_id_idx
    ON public.period_coin (period_id, coin_id);

CREATE INDEX ruler_coin_ruler_id_idx
    ON public.ruler_coin (ruler_id, coin_id);

CREATE INDEX coin_metal_idx
    ON public.coin (lower(metal));

CREATE INDEX coin_mint_idx
    ON public.coin (lower(mint))
    WHERE mint IS NOT NULL;

CREATE INDEX coin_purchase_price_idx
    ON public.coin (purchase_price)
    WHERE purchase_price IS NOT NULL;

CREATE INDEX coin_weight_idx
    ON public.coin (weight)
    WHERE weight IS NOT NULL;

CREATE INDEX coin_diameter_idx
    ON public.coin (diameter)
    WHERE diameter IS NOT NULL;

CREATE INDEX coin_created_at_idx
    ON public.coin (created_at);

CREATE INDEX coin_updated_at_idx
    ON public.coin (updated_at);
