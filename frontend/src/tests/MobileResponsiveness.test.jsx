import { render, screen, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmModal } from '../components/common/ConfirmModal';
import { LocationPermissionCard } from '../components/common/LocationPermissionCard';
import { AuthContext } from '../context/AuthContext';
import { LocationContext } from '../context/LocationContext';
import { WebSocketContext } from '../context/WebSocketContext';
import { DriverLayout } from '../layouts/DriverLayout';
import { PassengerLayout } from '../layouts/PassengerLayout';
import { AvailableBuses } from '../pages/passenger/AvailableBuses';
import { passengerService } from '../services/passengerService';

describe('Mobile-first responsiveness layout guarantees', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    sessionStorage.clear();
  });

  it('keeps PassengerLayout navbar single-row with non-clipping YATRIO wordmark and hides Live Tracking pill on xs', () => {
    const { container } = render(
      <AuthContext.Provider value={{ user: null, isAuthenticated: false, logout: vi.fn() }}>
        <LocationContext.Provider value={{ permissionState: 'prompt', position: null, gpsError: null, isOnline: true }}>
          <WebSocketContext.Provider value={{ connected: true, subscribe: vi.fn(() => () => {}), publish: vi.fn() }}>
            <MemoryRouter initialEntries={['/passenger/dashboard']}>
              <Routes>
                <Route element={<PassengerLayout />}>
                  <Route path="/passenger/dashboard" element={<div>Content</div>} />
                </Route>
              </Routes>
            </MemoryRouter>
          </WebSocketContext.Provider>
        </LocationContext.Provider>
      </AuthContext.Provider>
    );

    const root = container.firstChild;
    expect(root).toHaveClass('overflow-x-hidden');

    const header = container.querySelector('header');
    expect(header).toHaveClass('h-14', 'sm:h-16', 'z-[900]');

    const brandWordmark = within(header).getByText('YATRIO');
    expect(brandWordmark).toHaveClass('whitespace-nowrap', 'shrink-0');

    const headerLivePill = Array.from(header.querySelectorAll('a')).find((el) =>
      el.textContent?.includes('Live Tracking')
    );
    expect(headerLivePill).toHaveClass('hidden', 'sm:inline-flex', 'whitespace-nowrap', 'shrink-0');

    const drawer = container.querySelector('aside');
    expect(drawer).toHaveClass('z-[1001]');
  });

  it('keeps DriverLayout navbar non-overlapping and drawer layered above maps', () => {
    const { container } = render(
      <AuthContext.Provider value={{ user: { fullName: 'Ramesh Sharma', role: 'DRIVER' }, isAuthenticated: true, logout: vi.fn() }}>
        <LocationContext.Provider value={{ permissionState: 'prompt', position: null, gpsError: null, isOnline: true }}>
          <WebSocketContext.Provider value={{ connected: true, subscribe: vi.fn(() => () => {}), publish: vi.fn() }}>
            <MemoryRouter initialEntries={['/driver/dashboard']}>
              <Routes>
                <Route element={<DriverLayout />}>
                  <Route path="/driver/dashboard" element={<div>Driver Content</div>} />
                </Route>
              </Routes>
            </MemoryRouter>
          </WebSocketContext.Provider>
        </LocationContext.Provider>
      </AuthContext.Provider>
    );

    const header = container.querySelector('header');
    expect(header).toHaveClass('h-14', 'sm:h-16', 'z-[900]');
    expect(container.querySelector('aside')).toHaveClass('z-[1001]');
  });

  it('stacks AvailableBuses badges and gives route addresses full width on mobile', async () => {
    vi.spyOn(passengerService, 'searchBuses').mockResolvedValue([
      {
        tripId: 'trip-1',
        busName: 'Malwa express',
        registrationNumber: 'MP13AP0005',
        startName: 'Ujjain Bus Stand, Freeganj, Madhya Pradesh',
        destinationName: 'Vijay Nagar Square, Indore, Madhya Pradesh',
        trackingStatus: 'LIVE',
        pickupEligibilityStatus: 'CONFIRMATION_REQUIRED',
        pickupPolicy: 'BOTH',
        eligiblePickupName: 'Sanwer',
        walkingDistanceMeters: 120,
        lastUpdatedAt: new Date().toISOString(),
        eta: { displayText: 'Approximately 14 mins', remainingRoadDistanceMeters: 6400 },
        pickupGuidance: 'Intermediate town boarding requires driver confirmation.',
      },
    ]);

    render(
      <AuthContext.Provider value={{ user: null, isAuthenticated: false }}>
        <WebSocketContext.Provider value={{ connected: false, subscribe: vi.fn(() => () => {}) }}>
          <MemoryRouter
            initialEntries={[
              {
                pathname: '/passenger/available-buses',
                state: {
                  pickup: { name: 'Sanwer', lat: 22.97, lon: 75.84 },
                  destination: { name: 'Indore', lat: 22.71, lon: 75.85 },
                },
              },
            ]}
          >
            <Routes>
              <Route path="/passenger/available-buses" element={<AvailableBuses />} />
            </Routes>
          </MemoryRouter>
        </WebSocketContext.Provider>
      </AuthContext.Provider>
    );

    expect(await screen.findByText('Malwa express')).toBeInTheDocument();
    const regEl = screen.getByText('MP13AP0005');
    expect(regEl).toBeInTheDocument();

    const originText = screen.getByText('Ujjain Bus Stand, Freeganj, Madhya Pradesh');
    const routeBlock = originText.closest('div');
    expect(routeBlock).toHaveClass('w-full', 'min-w-0');

    const confirmationBadge = screen.getByText('Driver Confirmation Needed');
    expect(confirmationBadge).toHaveClass('whitespace-nowrap', 'shrink-0');
    expect(confirmationBadge.parentElement).toHaveClass('flex-wrap');
  });

  it('constrains ConfirmModal and stacks LocationPermissionCard cleanly on small screens', () => {
    const { container } = render(
      <>
        <LocationContext.Provider
          value={{
            permissionState: 'granted',
            isGpsUsable: true,
            position: { lat: 22.9779, lon: 75.8466, accuracy: 25 },
            gpsError: null,
            requestCurrentLocation: vi.fn(),
          }}
        >
          <LocationPermissionCard />
        </LocationContext.Provider>
        <ConfirmModal
          open
          title="Delete Bus"
          message="Remove this bus?"
          onConfirm={vi.fn()}
          onCancel={vi.fn()}
        />
      </>
    );

    const dialog = screen.getByRole('dialog');
    expect(dialog).toHaveClass('z-[1100]');
    expect(dialog.firstChild).toHaveClass('w-[calc(100%-1.5rem)]', 'max-w-lg', 'max-h-[90dvh]', 'overflow-y-auto');
    expect(container.firstChild).toHaveClass('flex-col', 'sm:flex-row');
  });
});
