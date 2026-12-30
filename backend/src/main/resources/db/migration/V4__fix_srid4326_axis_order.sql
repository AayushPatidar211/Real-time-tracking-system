-- Repair previously persisted SRID 4326 geometries whose internal MySQL WKB coordinates
-- were written swapped (lat, lon in binary slots instead of MySQL's expected lon, lat).
-- Detection condition targets India coordinates stored swapped: ST_Latitude > 60 and ST_Longitude < 40.

UPDATE route_segments rs
JOIN routes r ON rs.route_id = r.id
SET rs.segment_geometry = ST_GeomFromText(ST_AsText(rs.segment_geometry), 4326, 'axis-order=long-lat')
WHERE ST_Latitude(r.start_location) > 60 AND ST_Longitude(r.start_location) < 40;

UPDATE approved_pickup_zones apz
JOIN routes r ON apz.route_id = r.id
SET apz.zone_geometry = ST_GeomFromText(ST_AsText(apz.zone_geometry), 4326, 'axis-order=long-lat')
WHERE ST_Latitude(r.start_location) > 60 AND ST_Longitude(r.start_location) < 40;

UPDATE trips t
JOIN routes r ON t.route_id = r.id
SET t.confirmed_route_snapshot = ST_GeomFromText(ST_AsText(t.confirmed_route_snapshot), 4326, 'axis-order=long-lat')
WHERE ST_Latitude(r.start_location) > 60 AND ST_Longitude(r.start_location) < 40;

UPDATE trips
SET latest_location = ST_GeomFromText(ST_AsText(latest_location), 4326, 'axis-order=long-lat')
WHERE latest_location IS NOT NULL
  AND ST_Latitude(latest_location) > 60
  AND ST_Longitude(latest_location) < 40;

UPDATE route_stops
SET location = ST_GeomFromText(ST_AsText(location), 4326, 'axis-order=long-lat')
WHERE ST_Latitude(location) > 60 AND ST_Longitude(location) < 40;

UPDATE approved_pickup_points
SET location = ST_GeomFromText(ST_AsText(location), 4326, 'axis-order=long-lat')
WHERE ST_Latitude(location) > 60 AND ST_Longitude(location) < 40;

UPDATE location_history
SET location = ST_GeomFromText(ST_AsText(location), 4326, 'axis-order=long-lat')
WHERE ST_Latitude(location) > 60 AND ST_Longitude(location) < 40;

UPDATE passenger_tracking_history
SET pickup_location = ST_GeomFromText(ST_AsText(pickup_location), 4326, 'axis-order=long-lat')
WHERE ST_Latitude(pickup_location) > 60 AND ST_Longitude(pickup_location) < 40;

UPDATE passenger_tracking_history
SET destination_location = ST_GeomFromText(ST_AsText(destination_location), 4326, 'axis-order=long-lat')
WHERE ST_Latitude(destination_location) > 60 AND ST_Longitude(destination_location) < 40;

UPDATE pickup_requests
SET pickup_location = ST_GeomFromText(ST_AsText(pickup_location), 4326, 'axis-order=long-lat')
WHERE ST_Latitude(pickup_location) > 60 AND ST_Longitude(pickup_location) < 40;

UPDATE routes
SET route_geometry = ST_GeomFromText(ST_AsText(route_geometry), 4326, 'axis-order=long-lat'),
    destination_location = ST_GeomFromText(ST_AsText(destination_location), 4326, 'axis-order=long-lat'),
    start_location = ST_GeomFromText(ST_AsText(start_location), 4326, 'axis-order=long-lat')
WHERE ST_Latitude(start_location) > 60 AND ST_Longitude(start_location) < 40;
