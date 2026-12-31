-- Soft delete support for buses and routes while preserving historical trips and tracking records
-- Single-clause ALTER TABLE statements without AFTER clauses for TiDB Cloud and MySQL 8 compatibility

ALTER TABLE buses ADD COLUMN deleted BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE buses ADD COLUMN deleted_at DATETIME(6) NULL;
ALTER TABLE buses DROP INDEX uq_buses_registration_number;

ALTER TABLE routes ADD COLUMN deleted BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE routes ADD COLUMN deleted_at DATETIME(6) NULL;

CREATE INDEX idx_buses_driver_deleted ON buses (driver_id, deleted);
CREATE INDEX idx_buses_reg_deleted ON buses (registration_number, deleted);
CREATE INDEX idx_routes_driver_deleted ON routes (driver_id, deleted);
