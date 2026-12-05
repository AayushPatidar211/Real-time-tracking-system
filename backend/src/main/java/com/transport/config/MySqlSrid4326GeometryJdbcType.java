package com.transport.config;

import com.transport.util.GeometryUtils;
import org.hibernate.spatial.dialect.mysql.MySQLGeometryJdbcType;
import org.hibernate.type.descriptor.ValueBinder;
import org.hibernate.type.descriptor.ValueExtractor;
import org.hibernate.type.descriptor.WrapperOptions;
import org.hibernate.type.descriptor.java.JavaType;
import org.locationtech.jts.geom.Geometry;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Custom Hibernate Spatial JdbcType for MySQL 8 SRID 4326 columns.
 * <p>
 * JTS follows Cartesian (X = longitude, Y = latitude), whereas MySQL 8 strictly enforces
 * EPSG:4326 (latitude, longitude) axis order on SRID 4326 spatial columns. This JdbcType
 * transparently swaps (lon, lat) <-> (lat, lon) at persistence boundaries so all Java services
 * keep standard JTS/GeoJSON (lon, lat) semantics while MySQL 8 stores native SRID 4326 geometries
 * and computes ellipsoidal meter distances in ST_Distance.
 */
public class MySqlSrid4326GeometryJdbcType extends MySQLGeometryJdbcType {

    public static final MySqlSrid4326GeometryJdbcType INSTANCE = new MySqlSrid4326GeometryJdbcType();

    @Override
    public <X> ValueBinder<X> getBinder(JavaType<X> javaType) {
        ValueBinder<X> delegate = super.getBinder(javaType);
        return new ValueBinder<>() {
            @Override
            public void bind(PreparedStatement st, X value, int index, WrapperOptions options) throws SQLException {
                delegate.bind(st, toMySqlAxisOrder(value), index, options);
            }

            @Override
            public void bind(CallableStatement st, X value, String name, WrapperOptions options) throws SQLException {
                delegate.bind(st, toMySqlAxisOrder(value), name, options);
            }

            @Override
            public Object getBindValue(X value, WrapperOptions options) throws SQLException {
                return delegate.getBindValue(toMySqlAxisOrder(value), options);
            }
        };
    }

    @Override
    public <X> ValueExtractor<X> getExtractor(JavaType<X> javaType) {
        ValueExtractor<X> delegate = super.getExtractor(javaType);
        return new ValueExtractor<>() {
            @Override
            public X extract(ResultSet rs, int paramIndex, WrapperOptions options) throws SQLException {
                return toJtsAxisOrder(delegate.extract(rs, paramIndex, options));
            }

            @Override
            public X extract(CallableStatement statement, int paramIndex, WrapperOptions options) throws SQLException {
                return toJtsAxisOrder(delegate.extract(statement, paramIndex, options));
            }

            @Override
            public X extract(CallableStatement statement, String paramName, WrapperOptions options) throws SQLException {
                return toJtsAxisOrder(delegate.extract(statement, paramName, options));
            }
        };
    }

    @SuppressWarnings("unchecked")
    private <X> X toMySqlAxisOrder(X value) {
        if (value instanceof Geometry geom && geom.getSRID() == GeometryUtils.SRID_WGS84) {
            return (X) GeometryUtils.swapXY(geom);
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    private <X> X toJtsAxisOrder(X value) {
        if (value instanceof Geometry geom && geom.getSRID() == GeometryUtils.SRID_WGS84) {
            return (X) GeometryUtils.swapXY(geom);
        }
        return value;
    }
}
