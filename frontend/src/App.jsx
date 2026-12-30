import { GoogleOAuthProvider } from '@react-oauth/google';
import { lazy, Suspense } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { ErrorBoundary } from './components/common/ErrorBoundary';
import { AuthProvider } from './context/AuthContext';
import { LocationProvider } from './context/LocationContext';
import { WebSocketProvider } from './context/WebSocketContext';
import { AuthLayout } from './layouts/AuthLayout';
import { DriverLayout } from './layouts/DriverLayout';
import { PassengerLayout } from './layouts/PassengerLayout';
import { ProtectedRoute } from './routes/ProtectedRoute';

const LandingPage = lazy(() => import('./pages/LandingPage').then((m) => ({ default: m.LandingPage })));
const NotFound = lazy(() => import('./pages/NotFound').then((m) => ({ default: m.NotFound })));
const ProfilePage = lazy(() => import('./pages/ProfilePage').then((m) => ({ default: m.ProfilePage })));

const DriverLogin = lazy(() => import('./pages/auth/DriverLogin').then((m) => ({ default: m.DriverLogin })));
const DriverSignup = lazy(() => import('./pages/auth/DriverSignup').then((m) => ({ default: m.DriverSignup })));
const PassengerLogin = lazy(() => import('./pages/auth/PassengerLogin').then((m) => ({ default: m.PassengerLogin })));
const PassengerSignup = lazy(() => import('./pages/auth/PassengerSignup').then((m) => ({ default: m.PassengerSignup })));

const DriverDashboard = lazy(() => import('./pages/driver/DriverDashboard').then((m) => ({ default: m.DriverDashboard })));
const MyBuses = lazy(() => import('./pages/driver/MyBuses').then((m) => ({ default: m.MyBuses })));
const AddBus = lazy(() => import('./pages/driver/AddBus').then((m) => ({ default: m.AddBus })));
const MyRoutes = lazy(() => import('./pages/driver/CreateRoute').then((m) => ({ default: m.MyRoutes })));
const CreateRoute = lazy(() => import('./pages/driver/CreateRoute').then((m) => ({ default: m.CreateRoute })));
const RoutePreview = lazy(() => import('./pages/driver/RoutePreview').then((m) => ({ default: m.RoutePreview })));
const ActiveTrip = lazy(() => import('./pages/driver/ActiveTrip').then((m) => ({ default: m.ActiveTrip })));
const DriverPickupRequests = lazy(() =>
  import('./pages/driver/DriverPickupRequests').then((m) => ({ default: m.DriverPickupRequests }))
);
const TripHistory = lazy(() => import('./pages/driver/TripHistory').then((m) => ({ default: m.TripHistory })));

const PassengerDashboard = lazy(() =>
  import('./pages/passenger/PassengerDashboard').then((m) => ({ default: m.PassengerDashboard }))
);
const AvailableBuses = lazy(() =>
  import('./pages/passenger/AvailableBuses').then((m) => ({ default: m.AvailableBuses }))
);
const LiveTracking = lazy(() => import('./pages/passenger/LiveTracking').then((m) => ({ default: m.LiveTracking })));
const TripProgress = lazy(() => import('./pages/passenger/TripProgress').then((m) => ({ default: m.TripProgress })));
const PassengerPickupRequests = lazy(() =>
  import('./pages/passenger/PassengerPickupRequests').then((m) => ({ default: m.PassengerPickupRequests }))
);
const TrackingHistory = lazy(() =>
  import('./pages/passenger/TrackingHistory').then((m) => ({ default: m.TrackingHistory }))
);

function RouteFallback() {
  return (
    <div className="min-h-screen flex items-center justify-center bg-[#F8F9FB] text-sm text-[#64748B]">
      Loading...
    </div>
  );
}

export default function App() {
  const googleClientId = import.meta.env.VITE_GOOGLE_CLIENT_ID?.trim();
  const content = (
    <ErrorBoundary>
      <BrowserRouter>
        <AuthProvider>
        <LocationProvider>
          <WebSocketProvider>
            <Suspense fallback={<RouteFallback />}>
              <Routes>
                <Route path="/" element={<LandingPage />} />

                <Route element={<AuthLayout />}>
                  <Route path="/driver/login" element={<DriverLogin />} />
                  <Route path="/driver/signup" element={<DriverSignup />} />
                  <Route path="/passenger/login" element={<PassengerLogin />} />
                  <Route path="/passenger/signup" element={<PassengerSignup />} />
                </Route>

                <Route element={<ProtectedRoute allowedRole="DRIVER" />}>
                  <Route element={<DriverLayout />}>
                    <Route path="/driver" element={<Navigate to="/driver/dashboard" replace />} />
                    <Route path="/driver/dashboard" element={<DriverDashboard />} />
                    <Route path="/driver/buses" element={<MyBuses />} />
                    <Route path="/driver/buses/new" element={<AddBus />} />
                    <Route path="/driver/routes" element={<MyRoutes />} />
                    <Route path="/driver/routes/new" element={<CreateRoute />} />
                    <Route path="/driver/routes/preview" element={<RoutePreview />} />
                    <Route path="/driver/active-trip" element={<ActiveTrip />} />
                    <Route path="/driver/pickup-requests" element={<DriverPickupRequests />} />
                    <Route path="/driver/history" element={<TripHistory />} />
                    <Route path="/driver/profile" element={<ProfilePage />} />
                  </Route>
                </Route>

                <Route element={<ProtectedRoute allowedRole="PASSENGER" allowGuest />}>
                  <Route element={<PassengerLayout />}>
                    <Route path="/passenger" element={<Navigate to="/passenger/dashboard" replace />} />
                    <Route path="/passenger/dashboard" element={<PassengerDashboard />} />
                    <Route path="/passenger/available-buses" element={<AvailableBuses />} />
                    <Route path="/passenger/live-tracking" element={<LiveTracking />} />
                    <Route path="/passenger/trip-progress" element={<TripProgress />} />
                    <Route path="/passenger/pickup-requests" element={<PassengerPickupRequests />} />
                    <Route path="/passenger/history" element={<TrackingHistory />} />
                    <Route path="/passenger/profile" element={<ProfilePage />} />
                  </Route>
                </Route>

                <Route path="*" element={<NotFound />} />
              </Routes>
            </Suspense>
          </WebSocketProvider>
        </LocationProvider>
        </AuthProvider>
      </BrowserRouter>
    </ErrorBoundary>
  );

  if (googleClientId && !googleClientId.startsWith('YOUR_')) {
    return <GoogleOAuthProvider clientId={googleClientId}>{content}</GoogleOAuthProvider>;
  }
  return content;
}
