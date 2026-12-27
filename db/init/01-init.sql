-- Migration user
CREATE
USER numismatics_liquibase
    WITH PASSWORD 'liquibase';

-- Application user
CREATE
USER numismatics
    WITH PASSWORD 'numismatics';

-- Database
CREATE
DATABASE numismatics
    OWNER numismatics_liquibase;

GRANT CONNECT
ON DATABASE numismatics TO numismatics;

-- Switch to the application database
\connect numismatics

-- Schema permissions
GRANT USAGE ON SCHEMA public TO numismatics;

-- Existing tables
GRANT
SELECT,
INSERT
,
UPDATE,
DELETE
ON ALL TABLES IN SCHEMA public TO numismatics;

-- Existing sequences
GRANT
USAGE,
SELECT
ON ALL SEQUENCES IN SCHEMA public TO numismatics;

-- Future tables created by Liquibase
ALTER
DEFAULT PRIVILEGES
    FOR ROLE numismatics_liquibase
    IN SCHEMA public
    GRANT
SELECT,
INSERT
,
UPDATE,
DELETE
ON TABLES TO numismatics;

-- Future sequences created by Liquibase
ALTER
DEFAULT PRIVILEGES
    FOR ROLE numismatics_liquibase
    IN SCHEMA public
    GRANT USAGE,
SELECT
ON SEQUENCES TO numismatics;
