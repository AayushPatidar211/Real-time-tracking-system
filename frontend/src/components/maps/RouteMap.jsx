import { useMemo } from 'react';
import { Marker, Polyline, Popup } from 'react-leaflet';
import { flattenLeafletPoints, geoJsonLinesToLeaflet, toLeafletLatLng } from '../../utils/geoUtils';
import { LeafletMap } from './LeafletMap';
import {
  approvedPickupMarkerIcon,
  destinationMarkerIcon,
  startMarkerIcon,
  stopMarkerIcon,
} from './MapIcons';

export function RouteMap({
  coordinates,
  start,
  destination,
  stops = [],
  approvedPickupPoints = [],
  alternativeRoutes = [],
  selectedOptionIndex = 0,
  className = 'h-[420px] w-full',
}) {
  const mainLines = useMemo(() => geoJsonLinesToLeaflet(coordinates), [coordinates]);
  const startLatLng = useMemo(() => (start ? toLeafletLatLng(start.lat, start.lon) : null), [start]);
  const destLatLng = useMemo(
    () => (destination ? toLeafletLatLng(destination.lat, destination.lon) : null),
    [destination]
  );

  const validStops = useMemo(
    () =>
      (stops || [])
        .map((stop, idx) => ({
          ...stop,
          idx,
          pos: toLeafletLatLng(stop?.lat, stop?.lon),
        }))
        .filter((s) => s.pos !== null),
    [stops]
  );

  const validPickups = useMemo(
    () =>
      (approvedPickupPoints || [])
        .map((pt, idx) => ({
          ...pt,
          idx,
          pos: toLeafletLatLng(pt?.lat, pt?.lon),
        }))
        .filter((p) => p.pos !== null),
    [approvedPickupPoints]
  );

  const boundsPoints = useMemo(() => {
    const pts = [...flattenLeafletPoints(mainLines)];
    if (startLatLng) pts.push(startLatLng);
    if (destLatLng) pts.push(destLatLng);
    for (const s of validStops) pts.push(s.pos);
    for (const p of validPickups) pts.push(p.pos);
    return pts;
  }, [mainLines, startLatLng, destLatLng, validStops, validPickups]);

  return (
    <LeafletMap boundsPoints={boundsPoints} className={className}>
      {alternativeRoutes.map((opt, idx) => {
        if (idx === selectedOptionIndex) return null;
        const altLines = geoJsonLinesToLeaflet(opt.coordinates);
        return altLines.map((line, lineIdx) => (
          <Polyline
            key={`alt-${idx}-${lineIdx}`}
            positions={line}
            pathOptions={{ color: '#94A3B8', weight: 4, dashArray: '6 6', opacity: 0.75 }}
          />
        ));
      })}

      {mainLines.map((line, idx) => (
        <Polyline
          key={`main-${idx}`}
          positions={line}
          pathOptions={{ color: '#F5A623', weight: 5, opacity: 0.92 }}
        />
      ))}

      {startLatLng && (
        <Marker position={startLatLng} icon={startMarkerIcon}>
          <Popup>Start: {start.name}</Popup>
        </Marker>
      )}

      {validStops.map((stop) => (
        <Marker key={`stop-${stop.idx}`} position={stop.pos} icon={stopMarkerIcon}>
          <Popup>
            Stop {stop.stopOrder || stop.idx + 1}: {stop.stopName}
          </Popup>
        </Marker>
      ))}

      {validPickups.map((pt) => (
        <Marker key={`pickup-${pt.idx}`} position={pt.pos} icon={approvedPickupMarkerIcon}>
          <Popup>Approved Pickup: {pt.locationName}</Popup>
        </Marker>
      ))}

      {destLatLng && (
        <Marker position={destLatLng} icon={destinationMarkerIcon}>
          <Popup>Destination: {destination.name}</Popup>
        </Marker>
      )}
    </LeafletMap>
  );
}
