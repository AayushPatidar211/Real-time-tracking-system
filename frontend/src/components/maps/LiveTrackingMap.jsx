import { useEffect, useRef, useState } from 'react';
import { Marker, Polyline, Popup } from 'react-leaflet';
import { flattenLeafletPoints, geoJsonLinesToLeaflet } from '../../utils/geoUtils';
import { LeafletMap } from './LeafletMap';
import {
  approvedPickupMarkerIcon,
  busMarkerIcon,
  destinationMarkerIcon,
  pickupMarkerIcon,
  stopMarkerIcon,
} from './MapIcons';

function SmoothBusMarker({ lat, lon, label }) {
  const [renderPos, setRenderPos] = useState([lat, lon]);
  const prevPosRef = useRef([lat, lon]);
  const rafRef = useRef(null);

  useEffect(() => {
    const startPos = prevPosRef.current;
    const endPos = [lat, lon];
    if (startPos[0] === endPos[0] && startPos[1] === endPos[1]) return;

    const startTime = performance.now();
    const duration = 900;

    const step = (now) => {
      const progress = Math.min(1, (now - startTime) / duration);
      const nextLat = startPos[0] + (endPos[0] - startPos[0]) * progress;
      const nextLon = startPos[1] + (endPos[1] - startPos[1]) * progress;
      setRenderPos([nextLat, nextLon]);
      if (progress < 1) {
        rafRef.current = requestAnimationFrame(step);
      } else {
        prevPosRef.current = endPos;
      }
    };

    rafRef.current = requestAnimationFrame(step);
    return () => {
      if (rafRef.current) cancelAnimationFrame(rafRef.current);
      prevPosRef.current = endPos;
    };
  }, [lat, lon]);

  return (
    <Marker position={renderPos} icon={busMarkerIcon}>
      <Popup>{label}</Popup>
    </Marker>
  );
}

export function LiveTrackingMap({
  routeCoordinates,
  busLocation,
  busLabel = 'Live Bus',
  pickup,
  destination,
  stops = [],
  approvedPickupPoints = [],
  className = 'h-[50dvh] lg:h-[680px] w-full',
}) {
  const [recenterSignal, setRecenterSignal] = useState(0);
  const routeLines = geoJsonLinesToLeaflet(routeCoordinates);
  const initialBoundsRef = useRef(null);

  if (!initialBoundsRef.current) {
    const pts = [...flattenLeafletPoints(routeLines)];
    if (busLocation) pts.push([busLocation.lat, busLocation.lon]);
    if (pickup) pts.push([pickup.lat, pickup.lon]);
    if (destination) pts.push([destination.lat, destination.lon]);
    if (pts.length > 0) {
      initialBoundsRef.current = pts;
    }
  }

  const handleRecenter = () => {
    const pts = [...flattenLeafletPoints(routeLines)];
    if (busLocation) pts.push([busLocation.lat, busLocation.lon]);
    if (pickup) pts.push([pickup.lat, pickup.lon]);
    if (destination) pts.push([destination.lat, destination.lon]);
    initialBoundsRef.current = pts;
    setRecenterSignal((n) => n + 1);
  };

  return (
    <LeafletMap
      boundsPoints={initialBoundsRef.current}
      recenterSignal={recenterSignal}
      onRecenter={handleRecenter}
      className={className}
    >
      {routeLines.map((line, idx) => (
        <Polyline
          key={`track-line-${idx}`}
          positions={line}
          pathOptions={{ color: '#1677FF', weight: 5, opacity: 0.9 }}
        />
      ))}

      {stops.map((stop, idx) => (
        <Marker key={`stop-${stop.id || idx}`} position={[stop.lat, stop.lon]} icon={stopMarkerIcon}>
          <Popup>
            Stop {stop.stopOrder || idx + 1}: {stop.stopName}
          </Popup>
        </Marker>
      ))}

      {approvedPickupPoints.map((pt, idx) => (
        <Marker key={`ap-${pt.id || idx}`} position={[pt.lat, pt.lon]} icon={approvedPickupMarkerIcon}>
          <Popup>Approved Pickup: {pt.locationName}</Popup>
        </Marker>
      ))}

      {pickup && (
        <Marker position={[pickup.lat, pickup.lon]} icon={pickupMarkerIcon}>
          <Popup>Pickup: {pickup.name}</Popup>
        </Marker>
      )}

      {destination && (
        <Marker position={[destination.lat, destination.lon]} icon={destinationMarkerIcon}>
          <Popup>Destination: {destination.name}</Popup>
        </Marker>
      )}

      {busLocation?.lat != null && busLocation?.lon != null && (
        <SmoothBusMarker lat={busLocation.lat} lon={busLocation.lon} label={busLabel} />
      )}
    </LeafletMap>
  );
}
