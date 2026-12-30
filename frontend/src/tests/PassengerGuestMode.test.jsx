import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthContext } from '../context/AuthContext';
import { LocationContext } from '../context/LocationContext';
import { WebSocketContext } from '../context/WebSocketContext';
import { PassengerLayout } from '../layouts/PassengerLayout';
import { ProfilePage } from '../pages/ProfilePage';
import { PassengerDashboard } from '../pages/passenger/PassengerDashboard';
import { PassengerPickupRequests } from '../pages/passenger/PassengerPickupRequests';
import { TrackingHistory } from '../pages/passenger/TrackingHistory';
import { ProtectedRoute } from '../routes/ProtectedRoute';
import { passengerService, pickupService } from '../services/passengerService';

function LoginRouteSpy() {
  const location = useLocation();
  return <div data-testid="login-spy" data-from={String(location.state?.from || '')} />;
}

function renderGuestRoutes(initialEntry) {
  const authValue = {
    user: null,
    loading: false,
    isAuthenticated: false,
    logout: vi.fn(),
  };

  const locationValue = {
    permissionState: 'prompt',
    position: null,
    gpsError: null,
    requestCurrentLocation: vi.fn(),
  };

  const wsValue = {
    connected: true,
    subscribe: vi.fn(() => () => { }),
    publish: vi.fn(),
    reconnect: vi.fn(),
  };

  return render(
    <AuthContext.Provider value={authValue}>
      <LocationContext.Provider value={locationValue}>
        <WebSocketContext.Provider value={wsValue}>
          <MemoryRouter initialEntries={[initialEntry]}>
            <Routes>
              <Route path="/passenger/login" element={<LoginRouteSpy />} />
              <Route element={<ProtectedRoute allowedRole="PASSENGER" allowGuest />}>
                <Route element={<PassengerLayout />}>
                  <Route path="/passenger/dashboard" element={<PassengerDashboard />} />
                  <Route path="/passenger/pickup-requests" element={<PassengerPickupRequests />} />
                  <Route path="/passenger/history" element={<TrackingHistory />} />
                  <Route path="/passenger/profile" element={<ProfilePage />} />
                </Route>
              </Route>
            </Routes>
          </MemoryRouter>
        </WebSocketContext.Provider>
      </LocationContext.Provider>
    </AuthContext.Provider>
  );
}

describe('Passenger Guest-First Mode & Login Gates', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    sessionStorage.clear();
  });

  it('renders /passenger/dashboard for guests without redirecting or calling /passenger/history', () => {
    const historySpy = vi.spyOn(passengerService, 'getHistory').mockResolvedValue({ content: [] });
    renderGuestRoutes('/passenger/dashboard');

    expect(screen.getByText(/Welcome, Guest/i)).toBeInTheDocument();
    expect(screen.getByText(/Find Your Bus/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Guest/i })).toBeInTheDocument();
    expect(screen.queryByTestId('login-spy')).not.toBeInTheDocument();
    expect(historySpy).not.toHaveBeenCalled();
  });

  it('renders LoginRequiredCard inside PassengerLayout on /passenger/history without API calls and passes from state', () => {
    const historySpy = vi.spyOn(passengerService, 'getHistory').mockResolvedValue({ content: [] });
    renderGuestRoutes('/passenger/history');

    expect(screen.getByRole('heading', { name: 'Tracking History' })).toBeInTheDocument();
    expect(screen.getByText('Login to View Your Tracking History')).toBeInTheDocument();
    expect(historySpy).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: /Login \/ Sign Up/i }));
    expect(screen.getByTestId('login-spy')).toHaveAttribute('data-from', '/passenger/history');
  });

  it('renders LoginRequiredCard inside PassengerLayout on /passenger/pickup-requests without API calls and passes from state', () => {
    const reqSpy = vi.spyOn(pickupService, 'getMyRequests').mockResolvedValue({ content: [] });
    renderGuestRoutes('/passenger/pickup-requests');

    expect(screen.getByRole('heading', { name: 'Pickup Requests' })).toBeInTheDocument();
    expect(screen.getByText('Login to Manage Pickup Requests')).toBeInTheDocument();
    expect(reqSpy).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: /Login \/ Sign Up/i }));
    expect(screen.getByTestId('login-spy')).toHaveAttribute('data-from', '/passenger/pickup-requests');
  });

  it('renders LoginRequiredCard inside PassengerLayout on /passenger/profile and passes from state', () => {
    renderGuestRoutes('/passenger/profile');

    expect(screen.getByRole('heading', { name: 'Profile' })).toBeInTheDocument();
    expect(screen.getByText('Login to View Your Profile')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Login \/ Sign Up/i }));
    expect(screen.getByTestId('login-spy')).toHaveAttribute('data-from', '/passenger/profile');
  });

  it('renders white collapsible sidebar with top YATRIO header and active amber pill', () => {
    const { container } = renderGuestRoutes('/passenger/dashboard');
    const aside = container.querySelector('aside');

    expect(aside).toHaveClass('bg-white', 'w-60');
    expect(screen.getAllByText('YATRIO').length).toBeGreaterThan(0);

    const toggleBtn = screen.getByRole('button', { name: /Collapse Sidebar/i });
    fireEvent.click(toggleBtn);
    expect(aside).toHaveClass('lg:w-20');
    expect(screen.getByRole('button', { name: /Expand Sidebar/i })).toBeInTheDocument();
  });
});
