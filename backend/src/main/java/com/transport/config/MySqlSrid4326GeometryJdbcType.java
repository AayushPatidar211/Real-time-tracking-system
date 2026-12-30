package com.transport.config;

import org.hibernate.spatial.dialect.mysql.MySQLGeometryJdbcType;

/**
 * Custom Hibernate Spatial JdbcType for MySQL 8 SRID 4326 columns.
 * <p>
 * MySQL 8 stores coordinates in its internal binary {@code MYSQL_WKB} format in (longitude, latitude)
 * order even for SRID 4326 columns (matching {@code ST_GeomFromText(..., 4326, 'axis-order=long-lat')}),
 * even though WKT {@code ST_AsText(...)} prints (latitude longitude) by default.
 * Because JTS/GeoJSON also use (X = longitude, Y = latitude), delegating directly to
 * {@link MySQLGeometryJdbcType} without swapping ordinates keeps JPA-persisted geometries aligned
 * with native MySQL 8 {@code MBRIntersects} and {@code ST_Distance} spatial queries.
 */
public class MySqlSrid4326GeometryJdbcType extends MySQLGeometryJdbcType {

    public static final MySqlSrid4326GeometryJdbcType INSTANCE = new MySqlSrid4326GeometryJdbcType();
}
