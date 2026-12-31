import {
  ArrowRight,
  BusFront,
  Check,
  Clock,
  Menu,
  Navigation,
  Radio,
  Route as RouteIcon,
  Send,
  ShieldCheck,
  X,
} from 'lucide-react';
import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { AnimatedHeadingH3 } from '../components/common/AnimatedHeadingH3';
import { AnimatedStepper, Step } from '../components/common/AnimatedStepper';
import { BrandLogo } from '../components/common/BrandLogo';
import { RevealOnScroll } from '../components/common/RevealOnScroll';
import { useAuth } from '../hooks/useAuth';

const FEATURE_STEPS = [
  {
    id: 1,
    shortLabel: 'Signup',
    title: 'Quick Driver & Passenger Onboarding',
    description:
      'Drivers create verified accounts in seconds using mobile credentials or Google Sign-In, while passengers can search and track buses immediately as guests.',
    capabilityLabel: 'Key Capability',
    capabilityValue: 'Role-isolated JWT + Google OAuth',
    previewTag: 'STEP 1 • ONBOARDING',
    previewHeading: 'Driver Account Ready',
    previewRows: [
      { label: 'Account Role', value: 'DRIVER' },
      { label: 'Auth Mode', value: 'Mobile or Google' },
      { label: 'Session Guard', value: 'Stateless JWT' },
    ],
    previewBadge: 'Zero-friction passenger guest access',
  },
  {
    id: 2,
    shortLabel: 'Add Bus Details',
    title: 'Indian Fleet & Bus Registration',
    description:
      'Register local, private, or intercity buses with normalized Indian registration plates and prevent duplicate simultaneous active trips per vehicle.',
    capabilityLabel: 'Key Capability',
    capabilityValue: 'Unique fleet constraints',
    previewTag: 'STEP 2 • FLEET SETUP',
    previewHeading: 'Bus Registered',
    previewRows: [
      { label: 'Bus Name', value: 'Local Express' },
      { label: 'Plate Format', value: 'MP09AB1234' },
      { label: 'Active Guard', value: '1 Trip / Bus' },
    ],
    previewBadge: 'Multi-bus driver fleet management',
  },
  {
    id: 3,
    shortLabel: 'Route Preview',
    title: 'Confirmed Road Routes & Pickup Policies',
    description:
      'Build real road routes with Geoapify turn-by-turn geometry, reorder intermediate stops, and pick fixed-stop, flexible roadside, or hybrid pickup policies.',
    capabilityLabel: 'Key Capability',
    capabilityValue: 'MySQL 8 SRID 4326 spatial matching',
    previewTag: 'STEP 3 • ROAD ROUTING',
    previewHeading: 'Indore → Ujjain',
    previewRows: [
      { label: 'Road Distance', value: '55.4 km' },
      { label: 'Mid-Route Stop', value: 'Sanwer' },
      { label: 'Pickup Policy', value: 'Stops + Roadside' },
    ],
    previewBadge: 'Direction-aware route matching',
  },
  {
    id: 4,
    shortLabel: 'Active Live Tracking',
    title: 'Real-Time GPS & Road ETAs',
    description:
      'Drivers stream live device GPS via watchPosition() and STOMP WebSocket while passengers see smooth bus movement and road-based arrival estimates.',
    capabilityLabel: 'Key Capability',
    capabilityValue: 'Live STOMP + road ETA',
    previewTag: 'LIVE • STOMP WEBSOCKET',
    previewHeading: 'Live Bus Tracking',
    previewRows: [
      { label: 'Next Boarding', value: 'Sanwer (~1.2 km)' },
      { label: 'Road ETA', value: 'Approx. 8–11 min' },
      { label: 'Freshness', value: 'Real-time updates' },
    ],
    previewBadge: 'Live STOMP + road ETA',
  },
];

const CAPABILITY_HIGHLIGHTS = [
  {
    icon: Radio,
    title: 'Live Driver GPS Telemetry',
    desc: 'Continuous driver location updates broadcast over authenticated STOMP WebSocket channels with jump and stale-signal guards.',
  },
  {
    icon: RouteIcon,
    title: 'Mid-Route Spatial Matching',
    desc: 'Discovers buses passing intermediate towns, fixed stops, and approved roadside bays without matching opposite-direction traffic.',
  },
  {
    icon: Clock,
    title: 'Road-Based Arrival ETAs',
    desc: 'Computes remaining road segment distances and planned stop dwell durations rather than misleading straight-line guesses.',
  },
  {
    icon: ShieldCheck,
    title: 'Guest-First Live Tracking',
    desc: 'Passengers search and track approaching buses immediately without signing up—and can log in anytime to save history or notify drivers.',
  },
];

function BrandMark({ light = false }) {
  return (
    <BrandLogo
      className={light ? 'w-8 h-8 shadow-xs' : 'w-9 h-9'}
      alt="YATRIO logo"
    />
  );
}

export function LandingPage() {
  const { user, isAuthenticated } = useAuth();
  const navigate = useNavigate();
  const [activeStepIndex, setActiveStepIndex] = useState(3);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  const currentStep = FEATURE_STEPS[activeStepIndex];
  const driverDestination =
    isAuthenticated && user?.role === 'DRIVER' ? '/driver/dashboard' : '/driver/login';
  const passengerDestination = '/passenger/dashboard';

  return (
    <div className="min-h-screen bg-white text-[#111827] flex flex-col overflow-x-hidden">
      {/* Sticky Top Navbar */}
      <header className="sticky top-0 z-30 bg-white/95 backdrop-blur border-b border-[#ECEEF2] animate-hero-fade-down">
        <div className="max-w-6xl mx-auto px-3 sm:px-6 h-14 sm:h-16 flex items-center justify-between gap-2 sm:gap-4">
          <Link to="/" className="flex items-center gap-2 sm:gap-2.5 group shrink-0">
            <span className="transition-transform duration-300 group-hover:scale-105 group-hover:-rotate-3 shrink-0">
              <BrandMark />
            </span>
            <span className="text-base sm:text-lg font-extrabold tracking-tight text-[#111827] whitespace-nowrap">
              YATRIO
            </span>
          </Link>

          <nav className="hidden md:flex items-center gap-7 text-sm font-medium text-slate-600">
            <Link to="/passenger/live-tracking" className="hover:text-[#111827] transition-colors">
              Track Live
            </Link>
            <Link to={driverDestination} className="hover:text-[#111827] transition-colors">
              Driver Portal
            </Link>
            {isAuthenticated ? (
              <Link
                to={user?.role === 'DRIVER' ? '/driver/dashboard' : '/passenger/dashboard'}
                className="hover:text-[#111827] transition-colors"
              >
                Dashboard
              </Link>
            ) : (
              <Link to="/passenger/login" className="hover:text-[#111827] transition-colors">
                Login
              </Link>
            )}
          </nav>

          <div className="flex items-center gap-2.5">
            <Link
              to={passengerDestination}
              className="group px-5 h-10 rounded-full bg-[#F5A623] hover:bg-[#E09416] text-white text-sm font-semibold inline-flex items-center justify-center gap-1.5 shadow-xs transition-all active:scale-[0.98]"
            >
              <span>Find My Bus</span>
              <ArrowRight className="w-3.5 h-3.5 transition-transform group-hover:translate-x-0.5" />
            </Link>
            <button
              type="button"
              onClick={() => setMobileMenuOpen((v) => !v)}
              className="md:hidden p-2 rounded-lg border border-[#ECEEF2] text-slate-700 cursor-pointer"
              aria-label="Toggle navigation menu"
            >
              {mobileMenuOpen ? <X className="w-5 h-5" /> : <Menu className="w-5 h-5" />}
            </button>
          </div>
        </div>

        {mobileMenuOpen && (
          <div className="md:hidden border-t border-[#ECEEF2] bg-white px-4 py-3 space-y-2 text-sm font-medium text-slate-700">
            <Link
              to="/passenger/live-tracking"
              onClick={() => setMobileMenuOpen(false)}
              className="block py-1.5"
            >
              Track Live
            </Link>
            <Link
              to={driverDestination}
              onClick={() => setMobileMenuOpen(false)}
              className="block py-1.5"
            >
              Driver Portal
            </Link>
            <Link
              to={isAuthenticated ? passengerDestination : '/passenger/login'}
              onClick={() => setMobileMenuOpen(false)}
              className="block py-1.5"
            >
              {isAuthenticated ? 'Dashboard' : 'Login'}
            </Link>
          </div>
        )}
      </header>

      {/* Hero Section */}
      <section className="bg-white overflow-hidden">
        <div className="max-w-6xl mx-auto px-4 sm:px-6 py-12 sm:py-16 lg:py-20 grid grid-cols-1 lg:grid-cols-12 gap-12 lg:gap-10 items-center">
          {/* Left: Animated Live Bus Tracking Phone Preview */}
          <div
            className="lg:col-span-5 flex justify-center animate-hero-fade-up"
            style={{ animationDelay: '250ms' }}
          >
            <div className="relative w-full max-w-[300px]">
              {/* Subtle ambient amber halo */}
              <div
                aria-hidden="true"
                className="absolute -inset-6 rounded-full bg-amber-300/20 blur-2xl pointer-events-none animate-halo-pulse"
              />
              <div className="relative rounded-[38px] border-[8px] border-[#1E2430] bg-white shadow-[0_24px_60px_-15px_rgba(15,23,42,0.22)] p-4 space-y-3.5">
                {/* Notch bar */}
                <div className="w-20 h-1.5 rounded-full bg-slate-200 mx-auto" />

                {/* Route badge row */}
                <div className="flex items-center justify-between gap-2 pt-0.5">
                  <span className="text-xs font-bold text-slate-900">Indore → Ujjain</span>
                  <span className="px-2.5 py-0.5 rounded-full bg-amber-50 border border-amber-200/80 text-[10px] font-semibold text-[#D97706] inline-flex items-center gap-1.5">
                    <span className="relative flex h-2 w-2">
                      <span className="animate-ping absolute inline-flex h-full w-full rounded-full bg-emerald-400 opacity-75" />
                      <span className="relative inline-flex rounded-full h-2 w-2 bg-emerald-500" />
                    </span>
                    Live GPS
                  </span>
                </div>

                {/* Live Animated Route Canvas */}
                <div className="relative w-full aspect-[240/200] rounded-2xl bg-[#F8F9FB] border border-[#ECEEF2] overflow-hidden">
                  <svg
                    viewBox="0 0 240 200"
                    preserveAspectRatio="none"
                    className="w-full h-full"
                    aria-hidden="true"
                  >
                    {/* Subtle road grid */}
                    <path
                      d="M0 50 H240 M0 100 H240 M0 150 H240 M60 0 V200 M120 0 V200 M180 0 V200"
                      stroke="#E2E8F0"
                      strokeWidth="1"
                      strokeDasharray="3 3"
                      fill="none"
                    />
                    <path
                      d="M15 35 Q85 85 110 130 T225 185"
                      stroke="#E2E8F0"
                      strokeWidth="5"
                      fill="none"
                    />
                    {/* Underlying inactive track */}
                    <path
                      d="M36 168 Q82 132 118 96 Q155 62 204 28"
                      stroke="#E2E8F0"
                      strokeWidth="5"
                      strokeLinecap="round"
                      fill="none"
                    />
                    {/* Flowing dashed amber active path */}
                    <path
                      d="M36 168 Q82 132 118 96 Q155 62 204 28"
                      stroke="#F5A623"
                      strokeWidth="4.5"
                      strokeLinecap="round"
                      strokeDasharray="8 6"
                      fill="none"
                      className="animate-route-flow"
                    />
                    {/* Pickup Green Stop */}
                    <circle cx="118" cy="96" r="5" fill="#16A34A" stroke="#FFFFFF" strokeWidth="2" />
                    {/* Destination Red Stop */}
                    <circle cx="204" cy="28" r="5" fill="#DC2626" stroke="#FFFFFF" strokeWidth="2" />
                  </svg>

                  {/* Smoothly gliding bus marker with pulsing GPS beacon */}
                  <div className="absolute -translate-x-1/2 -translate-y-1/2 animate-bus-glide">
                    <span className="relative flex items-center justify-center w-9 h-9">
                      <span className="animate-ping absolute inline-flex h-8 w-8 rounded-full bg-[#F5A623] opacity-40" />
                      <span className="relative w-6 h-6 rounded-full bg-[#F5A623] text-white shadow-md flex items-center justify-center border-2 border-white">
                        <BusFront className="w-3.5 h-3.5" />
                      </span>
                    </span>
                  </div>
                </div>

                {/* Bottom bus bar */}
                <div className="pt-1 space-y-2">
                  <div className="flex items-center justify-between">
                    <div>
                      <p className="text-xs font-bold text-slate-900">Local Express</p>
                      <p className="text-[11px] text-slate-500">Boarding: Sanwer Stop</p>
                    </div>
                    <span className="text-[10px] font-semibold text-[#D97706] bg-amber-50 px-2 py-0.5 rounded-full">
                      ~9 min ETA
                    </span>
                  </div>
                  <div className="h-1.5 w-full rounded-full bg-slate-100 overflow-hidden">
                    <div className="h-full rounded-full bg-[#F5A623] animate-progress-sync" />
                  </div>
                </div>
              </div>

              {/* Floating Mid-Route Match Card */}
              <div className="sm:absolute sm:-right-8 sm:bottom-10 mt-4 sm:mt-0 bg-white rounded-2xl border border-[#ECEEF2] shadow-[0_18px_40px_-10px_rgba(15,23,42,0.18)] p-3.5 w-full sm:w-48 space-y-2.5 animate-float-soft">
                <div className="flex items-center gap-2">
                  <span className="w-7 h-7 rounded-lg bg-amber-50 text-[#F5A623] flex items-center justify-center shrink-0">
                    <Send className="w-3.5 h-3.5" />
                  </span>
                  <div>
                    <p className="text-xs font-bold text-slate-900 leading-tight">Mid-Route Match</p>
                    <p className="text-[10px] text-slate-500">Road-based ETA</p>
                  </div>
                </div>
                <ul className="space-y-1.5 text-[11px] font-medium text-slate-700">
                  <li className="flex items-center gap-2">
                    <span className="w-2 h-2 rounded-full bg-emerald-500 shrink-0" />
                    <span>Sanwer Pickup</span>
                  </li>
                  <li className="flex items-center gap-2">
                    <span className="w-2 h-2 rounded-full bg-[#F5A623] shrink-0" />
                    <span>Approaching Bus</span>
                  </li>
                  <li className="flex items-center gap-2">
                    <span className="w-2 h-2 rounded-full bg-red-500 shrink-0" />
                    <span>Ujjain Drop-off</span>
                  </li>
                </ul>
              </div>
            </div>
          </div>

          {/* Right: Editorial Hero Copy & Staggered Entrance */}
          <div className="lg:col-span-7 space-y-5 text-center lg:text-left">


            <h1
              className="text-4xl sm:text-5xl font-extrabold tracking-tight text-[#111827] leading-[1.12] animate-hero-fade-up"
              style={{ animationDelay: '100ms' }}
            >
              The Smarter Way to Travel by Local Bus{' '}
              <span className="block text-[#F5A623]">In Your City</span>
            </h1>

            <AnimatedHeadingH3
              text="Live Routes. Real ETAs. Zero Guesswork."
              triggerOnView={false}
              delayMs={180}
              staggerMs={20}
              className="!text-lg sm:!text-xl md:!text-2xl text-[#F5A623] hover:text-[#D97706]"
            />

            <p
              className="text-sm sm:text-base text-slate-500 max-w-xl mx-auto lg:mx-0 leading-relaxed animate-hero-fade-up"
              style={{ animationDelay: '200ms' }}
            >
              Real-time GPS tracking, accurate road ETAs, and mid-route bus discovery for local, private, and
              intercity public transport buses—powered by our Real-Time Public Transport Tracking System.
            </p>

            <div
              className="flex flex-col sm:flex-row items-center justify-center lg:justify-start gap-3.5 pt-2 animate-hero-fade-up"
              style={{ animationDelay: '300ms' }}
            >
              <Link
                to={passengerDestination}
                className="group w-full sm:w-auto px-7 h-12 rounded-full bg-[#F5A623] hover:bg-[#E09416] text-white text-sm font-semibold inline-flex items-center justify-center gap-2 shadow-sm transition-all active:scale-[0.98]"
              >
                <span>Find My Bus</span>
                <ArrowRight className="w-4 h-4 transition-transform group-hover:translate-x-1" />
              </Link>
              <Link
                to={driverDestination}
                className="w-full sm:w-auto px-7 h-12 rounded-full bg-white border border-slate-300 hover:border-[#F4BA4E] hover:bg-amber-50/40 text-slate-800 text-sm font-semibold inline-flex items-center justify-center transition-all active:scale-[0.98]"
              >
                Driver Portal
              </Link>
            </div>

            {!isAuthenticated && (
              <p
                className="text-xs text-slate-500 pt-1 animate-hero-fade-up"
                style={{ animationDelay: '380ms' }}
              >
                Want to save history or register a bus?{' '}
                <Link to="/passenger/signup" className="text-[#D97706] font-semibold hover:underline">
                  Passenger Sign Up
                </Link>{' '}
                ·{' '}
                <Link to="/driver/signup" className="text-[#D97706] font-semibold hover:underline">
                  Driver Sign Up
                </Link>
              </p>
            )}
          </div>
        </div>
      </section>

      {/* Local Bus Features Stepper Section */}
      <section className="bg-[#F8F9FB] border-t border-[#ECEEF2] py-16 lg:py-20">
        <div className="max-w-6xl mx-auto px-4 sm:px-6">
          <RevealOnScroll className="text-center max-w-2xl mx-auto space-y-2.5">
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
              Live Tracking &amp; Smart Routing
            </p>
            <AnimatedHeadingH3
              text="Local Bus Features"
              staggerMs={28}
              className="text-2xl sm:text-3xl lg:text-4xl font-extrabold text-[#F5A623] hover:text-[#D97706]"
            />
            <p className="text-sm text-slate-500">
              Built for intercity and local public &amp; private operators—from quick registration to real-time route
              progress.
            </p>
          </RevealOnScroll>

          <div className="mt-12 grid grid-cols-1 lg:grid-cols-12 gap-10 items-center max-w-5xl mx-auto">
            {/* Left Compact Phone Preview */}
            <RevealOnScroll delay={100} className="lg:col-span-5 flex justify-center">
              <div className="w-full max-w-[270px] rounded-[30px] border-[7px] border-[#1E2430] bg-white shadow-[0_22px_50px_-15px_rgba(15,23,42,0.2)] p-4 space-y-3.5 transition-all duration-300 hover:-translate-y-1 hover:shadow-xl">
                <div key={currentStep.id} className="space-y-3.5 animate-step-swap">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="text-[10px] font-bold uppercase tracking-wider text-[#D97706]">
                        {currentStep.previewTag}
                      </p>
                      <h4 className="text-sm font-bold text-slate-900 mt-0.5">{currentStep.previewHeading}</h4>
                    </div>
                    <span className="w-7 h-7 rounded-full bg-amber-50 text-[#F5A623] flex items-center justify-center shrink-0">
                      <Clock className="w-3.5 h-3.5" />
                    </span>
                  </div>

                  <div className="space-y-2">
                    {currentStep.previewRows.map((row) => (
                      <div
                        key={row.label}
                        className="bg-[#F8F9FB] border border-[#ECEEF2] rounded-xl px-3 py-2 flex items-center justify-between gap-2 text-xs"
                      >
                        <span className="text-slate-500">{row.label}</span>
                        <span className="font-semibold text-slate-900 text-right">{row.value}</span>
                      </div>
                    ))}
                  </div>

                  <div className="rounded-xl bg-amber-50 border border-amber-200/70 px-3 py-2 flex items-center gap-2 text-xs font-medium text-amber-900">
                    <span className="w-4 h-4 rounded-full bg-[#F5A623] text-white flex items-center justify-center shrink-0">
                      <Check className="w-2.5 h-2.5" />
                    </span>
                    <span className="truncate">{currentStep.previewBadge}</span>
                  </div>
                </div>
              </div>
            </RevealOnScroll>

            {/* Right Interactive AnimatedStepper */}
            <RevealOnScroll delay={200} className="lg:col-span-7">
              <AnimatedStepper
                initialStep={4}
                backButtonText="Back"
                nextButtonText="Next Step"
                completeButtonText="Get Started"
                onStepChange={(step) => setActiveStepIndex(step - 1)}
                onFinalStepCompleted={() => navigate(passengerDestination)}
              >
                {FEATURE_STEPS.map((step) => (
                  <Step key={step.id} label={step.shortLabel}>
                    <div className="space-y-4">
                      <div className="space-y-2">
                        <AnimatedHeadingH3
                          text={step.title}
                          triggerOnView={false}
                          staggerMs={20}
                          className="!text-xl sm:!text-2xl text-slate-900 hover:text-[#D97706]"
                        />
                        <p className="text-[11px] font-bold uppercase tracking-wider text-[#D97706]">
                          STEP {step.id} OF {FEATURE_STEPS.length}
                        </p>
                        <p className="text-sm text-slate-600 leading-relaxed">{step.description}</p>
                      </div>

                      <div className="rounded-xl bg-[#FFFDF8] border border-amber-100 px-4 py-3 flex flex-wrap items-center justify-between gap-2 text-xs">
                        <span className="text-slate-500 font-medium">{step.capabilityLabel}</span>
                        <span className="font-semibold text-[#D97706] flex items-center gap-1.5">
                          <Navigation className="w-3.5 h-3.5" />
                          {step.capabilityValue}
                        </span>
                      </div>
                    </div>
                  </Step>
                ))}
              </AnimatedStepper>
            </RevealOnScroll>
          </div>
        </div>
      </section>

      {/* Capability Highlights Strip */}
      <section className="bg-white border-t border-[#ECEEF2] py-16 flex-1">
        <div className="max-w-6xl mx-auto px-4 sm:px-6 space-y-10">
          <RevealOnScroll className="text-center max-w-2xl mx-auto space-y-2">
            <p className="text-xs font-semibold uppercase tracking-wider text-[#D97706]">Built for Reliability</p>
            <h2 className="text-2xl sm:text-3xl font-extrabold text-[#111827]">
              Why Passengers &amp; Drivers Trust YATRIO
            </h2>
          </RevealOnScroll>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-5">
            {CAPABILITY_HIGHLIGHTS.map(({ icon: Icon, title, desc }, idx) => (
              <RevealOnScroll key={title} delay={idx * 100}>
                <div className="group h-full bg-[#F8F9FB] rounded-2xl border border-[#ECEEF2] p-5 space-y-3 transition-all duration-300 hover:-translate-y-1 hover:border-[#F4BA4E] hover:shadow-md hover:bg-white">
                  <div className="w-10 h-10 rounded-xl bg-amber-50 border border-amber-200/70 text-[#D97706] flex items-center justify-center transition-all duration-300 group-hover:scale-110 group-hover:bg-[#F5A623] group-hover:text-white group-hover:border-[#F5A623]">
                    <Icon className="w-5 h-5" />
                  </div>
                  <h3 className="text-base font-bold text-[#111827]">{title}</h3>
                  <p className="text-xs sm:text-sm text-slate-600 leading-relaxed">{desc}</p>
                </div>
              </RevealOnScroll>
            ))}
          </div>
        </div>
      </section>

      {/* Amber Brand Footer */}
      <footer className="bg-[#F5A623] text-white">
        <div className="max-w-6xl mx-auto px-4 sm:px-6 py-4 flex flex-col sm:flex-row items-center justify-between gap-3 text-xs">
          <div className="flex items-center gap-2 font-bold text-sm">
            <BrandMark light />
            <span>YATRIO</span>
          </div>

          <div className="flex flex-wrap items-center justify-center gap-5 font-medium text-white/95">
            <Link to="/passenger/live-tracking" className="hover:underline">
              Track Live
            </Link>
            <Link to="/passenger/dashboard" className="hover:underline">
              Find My Bus
            </Link>
            <Link to="/driver/login" className="hover:underline">
              Driver Portal
            </Link>
            <Link to="/passenger/login" className="hover:underline">
              Login
            </Link>
          </div>

          <span className="text-white/90">© 2026 YATRIO. All rights reserved.</span>
        </div>
      </footer>
    </div>
  );
}
