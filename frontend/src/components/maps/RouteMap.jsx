import { Marker, Polyline, Popup } from 'react-leaflet';
import { flattenLeafletPoints, geoJsonLinesToLeaflet } from '../../utils/geoUtils';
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
  const mainLines = geoJsonLinesToLeaflet(coordinates);
  const boundsPoints = [...flattenLeafletPoints(mainLines)];
  if (start) boundsPoints.push([start.lat, start.lon]);
  if (destination) boundsPoints.push([destination.lat, destination.lon]);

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
          pathOptions={{ color: '#1677FF', weight: 5, opacity: 0.9 }}
        />
      ))}

      {start && (
        <Marker position={[start.lat, start.lon]} icon={startMarkerIcon}>
          <Popup>Start: {start.name}</Popup>
        </Marker>
      )}

      {stops.map((stop, idx) => (
        <Marker key={`stop-${idx}`} position={[stop.lat, stop.lon]} icon={stopMarkerIcon}>
          <Popup>
            Stop {stop.stopOrder || idx + 1}: {stop.stopName}
          </Popup>
        </Marker>
      ))}

      {approvedPickupPoints.map((pt, idx) => (
        <Marker key={`pickup-${idx}`} position={[pt.lat, pt.lon]} icon={approvedPickupMarkerIcon}>
          <Popup>Approved Pickup: {pt.locationName}</Popup>
        </Marker>
      ))}

      {destination && (
        <Marker position={[destination.lat, destination.lon]} icon={destinationMarkerIcon}>
          <Popup>Destination: {destination.name}</Popup>
        </Marker>
      )}
    </LeafletMap>
  );
}
