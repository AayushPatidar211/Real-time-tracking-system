import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthContext } from '../context/AuthContext';
import { WebSocketContext } from '../context/WebSocketContext';
import { LiveTracking } from '../pages/passenger/LiveTracking';
import { TripProgress } from '../pages/passenger/TripProgress';
import { locationApiService, passengerService } from '../services/passengerService';

vi.mock('../components/maps/LiveTrackingMap', () => ({
  LiveTrackingMap: () => <div data-testid="mock-live-map" />,
}));

describe('Passenger LiveTracking & TripProgress', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    sessionStorage.clear();
  });

  it('does not subscribe to STOMP for COMPLETED trips and picks nearest stop for walking route', async () => {
    const subscribe = vi.fn(() => vi.fn());
    vi.spyOn(passengerService, 'getPublicTripSnapshot').mockResolvedValue({
      tripId: 'trip-1',
      busName: 'Malwa Express',
      registrationNumber: 'MP09AB1234',
      startName: 'Indore',
      destinationName: 'Ujjain',
      tripStatus: 'COMPLETED',
      gpsTrackingStatus: 'LIVE',
      pickupName: 'Sanwer Road',
      pickupLat: 22.85,
      pickupLon: 75.85,
      passengerDestinationName: 'Ujjain',
      passengerDestinationLat: 23.17,
      passengerDestinationLon: 75.78,
      stops: [
        { id: 's1', stopOrder: 1, stopName: 'Far Origin Stop', lat: 22.71, lon: 75.85, routeProgressMeters: 0 },
        { id: 's2', stopOrder: 2, stopName: 'Sanwer Nearest Stop', lat: 22.852, lon: 75.85, routeProgressMeters: 15000 },
      ],
      approvedPickupPoints: [],
      routeCoordinates: [],
      eta: { etaAvailable: false, displayText: 'ETA unavailable' },
    });

    render(
      <MemoryRouter initialEntries={['/passenger/live-tracking?tripId=trip-1']}>
        <AuthContext.Provider value={{ user: null, isAuthenticated: false }}>
          <WebSocketContext.Provider value={{ connected: true, subscribe, publish: vi.fn(), reconnect: vi.fn() }}>
            <Routes>
              <Route path="/passenger/live-tracking" element={<LiveTracking />} />
            </Routes>
          </WebSocketContext.Provider>
        </AuthContext.Provider>
      </MemoryRouter>
    );

    expect(await screen.findByText('This bus trip has ended.')).toBeInTheDocument();
    expect(subscribe).not.toHaveBeenCalled();
  });

  it('picks nearest stop using haversineMeters instead of stops[0] for walking route', async () => {
    const subscribe = vi.fn(() => vi.fn());
    vi.spyOn(passengerService, 'getPublicTripSnapshot').mockResolvedValue({
      tripId: 'trip-2',
      busName: 'Active Express',
      registrationNumber: 'MP09CD9999',
      startName: 'Indore',
      destinationName: 'Ujjain',
      tripStatus: 'ACTIVE',
      gpsTrackingStatus: 'LIVE',
      pickupName: 'Sanwer Road',
      pickupLat: 22.85,
      pickupLon: 75.85,
      passengerDestinationName: 'Ujjain',
      passengerDestinationLat: 23.17,
      passengerDestinationLon: 75.78,
      stops: [
        { id: 's1', stopOrder: 1, stopName: 'Far Origin Stop', lat: 22.71, lon: 75.85, routeProgressMeters: 0 },
        { id: 's2', stopOrder: 2, stopName: 'Sanwer Nearest Stop', lat: 22.852, lon: 75.85, routeProgressMeters: 15000 },
      ],
      approvedPickupPoints: [],
      routeCoordinates: [],
      eta: { etaAvailable: true, displayText: 'Approximately 10 mins' },
    });

    const walkSpy = vi.spyOn(locationApiService, 'walkingRoute').mockResolvedValue({
      distanceMeters: 222,
      estimatedDurationSeconds: 180,
    });

    render(
      <MemoryRouter initialEntries={['/passenger/live-tracking?tripId=trip-2']}>
        <AuthContext.Provider value={{ user: null, isAuthenticated: false }}>
          <WebSocketContext.Provider value={{ connected: true, subscribe, publish: vi.fn(), reconnect: vi.fn() }}>
            <Routes>
              <Route path="/passenger/live-tracking" element={<LiveTracking />} />
            </Routes>
          </WebSocketContext.Provider>
        </AuthContext.Provider>
      </MemoryRouter>
    );

    const walkBtn = await screen.findByRole('button', { name: /Check Walking Distance to Stop/i });
    fireEvent.click(walkBtn);

    await waitFor(() => {
      expect(walkSpy).toHaveBeenCalledWith(
        expect.objectContaining({ lat: 22.85, lon: 75.85 }),
        expect.objectContaining({ name: 'Sanwer Nearest Stop', lat: 22.852 })
      );
    });
    expect(await screen.findByText(/Sanwer Nearest Stop/i)).toBeInTheDocument();
  });

  it('updates TripProgress stops live on STOMP location events', async () => {
    const handlers = {};
    const subscribe = vi.fn((dest, cb) => {
      handlers[dest] = cb;
      return vi.fn();
    });

    vi.spyOn(passengerService, 'getPublicTripSnapshot').mockResolvedValue({
      tripId: 'trip-live',
      busName: 'Ujjain Express',
      registrationNumber: 'MP09XY4321',
      startName: 'Indore',
      destinationName: 'Ujjain',
      tripStatus: 'ACTIVE',
      gpsTrackingStatus: 'LIVE',
      busProgressMeters: 1000,
      pickupProgressMeters: 15000,
      destinationProgressMeters: 40000,
      pickupName: 'Sanwer Stop',
      passengerDestinationName: 'Ujjain Stand',
      stops: [
        { id: 's1', stopOrder: 1, stopName: 'Aurobindo Hospital', lat: 22.76, lon: 75.85, routeProgressMeters: 5000 },
        { id: 's2', stopOrder: 2, stopName: 'Ninora Toll', lat: 22.95, lon: 75.82, routeProgressMeters: 28000 },
      ],
      eta: { etaAvailable: true, displayText: 'Approximately 15 mins', destinationEtaMinutes: 45 },
    });

    render(
      <MemoryRouter initialEntries={['/passenger/trip-progress?tripId=trip-live']}>
        <AuthContext.Provider value={{ user: null, isAuthenticated: false }}>
          <WebSocketContext.Provider value={{ connected: true, subscribe, publish: vi.fn(), reconnect: vi.fn() }}>
            <Routes>
              <Route path="/passenger/trip-progress" element={<TripProgress />} />
            </Routes>
          </WebSocketContext.Provider>
        </AuthContext.Provider>
      </MemoryRouter>
    );

    expect(await screen.findByText(/Stop 1: Aurobindo Hospital/i)).toBeInTheDocument();
    expect(screen.getByText('Before Pickup')).toBeInTheDocument();

    act(() => {
      handlers['/topic/trip/trip-live/location']?.({
        accepted: true,
        lat: 22.80,
        lon: 75.85,
        speed: 12,
        trackingStatus: 'LIVE',
        routeProgressMeters: 6200,
        routeDeviationStatus: 'ON_ROUTE',
      });
    });

    expect(await screen.findByText(/Current Bus Progress: 6\.2 km/i)).toBeInTheDocument();
    expect(screen.getByText('Passed')).toBeInTheDocument();
  });
});
