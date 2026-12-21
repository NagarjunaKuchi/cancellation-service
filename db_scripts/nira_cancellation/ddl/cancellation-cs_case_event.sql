-- -------------------------------------------------------------------------------------------------
-- Database Name: nira_cancellation
-- Object Name  : cs_case_event (+ monthly partitions, trigger, partition functions)
-- Purpose      : Append-only history and audit log, partitioned by month. Updates and deletes are rejected by trigger.
--
-- Created      : Dec-2026 (initial schema)
--
-- Modified Date        Comments / Remarks
-- ------------------------------------------------------------------------------------------
-- 21-Dec-2026          cs_ensure_event_partition() made SECURITY DEFINER (the application login has no CREATE right)
-- ------------------------------------------------------------------------------------------

CREATE TABLE cs_case_event (
    id             bigint       GENERATED ALWAYS AS IDENTITY,
    case_id        uuid         NOT NULL,
    event_seq      integer      NOT NULL,
    action         varchar(60)  NOT NULL,
    from_status    varchar(50),
    to_status      varchar(50),
    actor_id       varchar(100),
    actor_name     varchar(200),
    actor_role     varchar(50),
    comment        text,
    details        jsonb        NOT NULL DEFAULT '{}'::jsonb,
    correlation_id varchar(64),
    at             timestamptz  NOT NULL DEFAULT now(),
    PRIMARY KEY (id, at)
) PARTITION BY RANGE (at);
CREATE INDEX ix_cs_event_case ON cs_case_event (case_id, at);
COMMENT ON TABLE cs_case_event IS 'Append-only history and audit log. Partitioned by month; old partitions can be archived.';

CREATE FUNCTION cs_event_immutable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'cs_case_event is append-only (% not allowed)', TG_OP USING ERRCODE = '42501';
END $$;
CREATE TRIGGER trg_cs_event_no_update BEFORE UPDATE OR DELETE ON cs_case_event
    FOR EACH ROW EXECUTE FUNCTION cs_event_immutable();

-- SECURITY DEFINER: runs with the owner's rights, so the application login (data access only) can still create the next monthly partition.
-- search_path is pinned to the schema this script is deployed into.
CREATE FUNCTION cs_ensure_event_partition(p_month date) RETURNS text LANGUAGE plpgsql SECURITY DEFINER SET search_path FROM CURRENT AS $$
DECLARE
    v_start date := date_trunc('month', p_month)::date;
    v_end   date := (date_trunc('month', p_month) + interval '1 month')::date;
    v_name  text := format('cs_case_event_%s', to_char(v_start, 'YYYY_MM'));
BEGIN
    IF to_regclass(v_name) IS NULL THEN
        EXECUTE format('CREATE TABLE %I PARTITION OF cs_case_event FOR VALUES FROM (%L) TO (%L)', v_name, v_start, v_end);
    END IF;
    RETURN v_name;
END $$;

CREATE FUNCTION cs_ensure_event_partitions(p_months_ahead integer) RETURNS integer LANGUAGE plpgsql AS $$
DECLARE i integer;
BEGIN
    FOR i IN -1..p_months_ahead LOOP
        PERFORM cs_ensure_event_partition((current_date + (i || ' month')::interval)::date);
    END LOOP;
    RETURN p_months_ahead + 2;
END $$;
SELECT cs_ensure_event_partitions(12);
