import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ErrorBoundary } from '../components/common/ErrorBoundary';
import { AuthContext } from '../context/AuthContext';
import { LocationContext } from '../context/LocationContext';
import { DriverDashboard } from '../pages/driver/DriverDashboard';
import { busService } from '../services/busService';
import { routeService } from '../services/routeService';
import { tripService } from '../services/tripService';

function renderDriverDashboard({ isOnline = true } = {}) {
  return render(
    <MemoryRouter>
      <AuthContext.Provider
        value={{
          user: { id: 'driver-1', fullName: 'Ramesh Sharma', role: 'DRIVER' },
          isAuthenticated: true,
        }}
      >
        <LocationContext.Provider
          value={{
            permissionState: 'granted',
            position: { lat: 22.7196, lon: 75.8577, accuracy: 20 },
            gpsError: null,
            isOnline,
            isWatching: false,
            isGpsUsable: true,
            requestCurrentLocation: vi.fn(),
            startWatching: vi.fn(),
            stopWatching: vi.fn(),
          }}
        >
          <DriverDashboard />
        </LocationContext.Provider>
      </AuthContext.Provider>
    </MemoryRouter>
  );
}

describe('DriverDashboard & ErrorBoundary', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.spyOn(tripService, 'getActiveTrip').mockResolvedValue(null);
    vi.spyOn(busService, 'getMyBuses').mockResolvedValue([
      { id: 'bus-1', busName: 'Local Express', registrationNumber: 'MP09AB1234', inActiveTrip: false },
      { id: 'bus-2', busName: 'City Shuttle', registrationNumber: 'MP09CD5678', inActiveTrip: false },
    ]);
    vi.spyOn(routeService, 'getMyRoutes').mockResolvedValue([
      { id: 'route-1', routeName: 'Indore to Ujjain', distanceMeters: 55400, confirmed: true },
      { id: 'route-2', routeName: 'Indore to Dewas', distanceMeters: 36000, confirmed: true },
    ]);
    vi.spyOn(tripService, 'getHistory').mockResolvedValue({ content: [] });
  });

  it('mounts DriverDashboard and renders Start Trip button without ReferenceError', async () => {
    renderDriverDashboard({ isOnline: true });

    expect(await screen.findByRole('heading', { name: /Welcome, Ramesh Sharma/i })).toBeInTheDocument();
    const startBtn = await screen.findByRole('button', { name: /Start Trip/i });
    expect(startBtn).toBeEnabled();
  });

  it('does not re-fetch dashboard data when switching bus or route dropdowns', async () => {
    renderDriverDashboard({ isOnline: true });

    const busSelect = await screen.findByLabelText(/Select Bus/i);
    const routeSelect = await screen.findByLabelText(/Select Confirmed Route/i);

    expect(busService.getMyBuses).toHaveBeenCalledTimes(1);
    expect(routeService.getMyRoutes).toHaveBeenCalledTimes(1);

    fireEvent.change(busSelect, { target: { value: 'bus-2' } });
    fireEvent.change(routeSelect, { target: { value: 'route-2' } });

    expect(busSelect).toHaveValue('bus-2');
    expect(routeSelect).toHaveValue('route-2');
    expect(busService.getMyBuses).toHaveBeenCalledTimes(1);
    expect(routeService.getMyRoutes).toHaveBeenCalledTimes(1);
  });

  it('disables Start Trip button when browser is offline', async () => {
    renderDriverDashboard({ isOnline: false });

    const startBtn = await screen.findByRole('button', { name: /Start Trip/i });
    expect(startBtn).toBeDisabled();
  });

  it('catches render errors inside ErrorBoundary and shows Reload Page fallback', () => {
    const consoleSpy = vi.spyOn(console, 'error').mockImplementation(() => {});

    function BrokenComponent() {
      throw new Error('Test render boom');
    }

    render(
      <ErrorBoundary>
        <BrokenComponent />
      </ErrorBoundary>
    );

    expect(screen.getByText('Something went wrong')).toBeInTheDocument();
    expect(screen.getByText('Test render boom')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Reload Page/i })).toBeInTheDocument();

    consoleSpy.mockRestore();
  });

  it('shows Manage Bus when driver already has an active bus and Add Bus when fleet is empty', async () => {
    renderDriverDashboard({ isOnline: true });
    const manageLink = await screen.findByRole('link', { name: /Manage Bus/i });
    expect(manageLink).toHaveAttribute('href', '/driver/buses');

    vi.spyOn(busService, 'getMyBuses').mockResolvedValueOnce([]);
    renderDriverDashboard({ isOnline: true });
    const addLink = await screen.findByRole('link', { name: /Add Bus/i });
    expect(addLink).toHaveAttribute('href', '/driver/buses/new');
  });
});
