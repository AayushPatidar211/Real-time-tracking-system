# Real-Time Public Transport Tracking System

A production-oriented, full-stack web application for **local buses, private buses, and intercity public transport services**. Drivers share live GPS telemetry along confirmed road routes, while passengers discover approaching buses from intermediate towns, fixed bus stops, and eligible roadside pickup points, view road-based arrival estimates, and track buses live on an interactive map.

> **Scope Note:** This is a general public transport platform with strictly **two roles** (`DRIVER` and `PASSENGER`). It intentionally excludes admin panels, school/college bus modules, student management, ticket booking, and payment gateways.

---

## Table of Contents

- [Project Overview & Objectives](#project-overview--objectives)
- [Technology Stack](#technology-stack)
- [System Architecture](#system-architecture)
- [Driver & Passenger Workflows](#driver--passenger-workflows)
- [MySQL 8 & Spatial Database Design](#mysql-8--spatial-database-design)
- [Intelligent Route Matching Algorithm](#intelligent-route-matching-algorithm)
- [Road-Based ETA Calculation](#road-based-eta-calculation)
- [Spring Security & JWT Authentication](#spring-security--jwt-authentication)
- [REST API Reference](#rest-api-reference)
- [WebSocket & STOMP Destinations](#websocket--stomp-destinations)
- [Geoapify Configuration & Quota Protection](#geoapify-configuration--quota-protection)
- [Environment Variables](#environment-variables)
- [Local Development & Docker Setup](#local-development--docker-setup)
- [Testing](#testing)
- [Deployment Guide](#deployment-guide)
- [Security Considerations & Known Limitations](#security-considerations--known-limitations)

---

## Project Overview & Objectives

Public and private buses serving intercity corridors and intermediate towns rarely publish live arrival visibility for passengers waiting between major terminals. This system bridges that gap by:

1. Allowing drivers to register buses, build actual road-routed corridors with intermediate stops and pickup policies (`FIXED_STOPS`, `FLEXIBLE_PICKUP`, `BOTH`), and stream live browser GPS telemetry.
2. Using **MySQL 8 Spatial** (`SPATIAL INDEX`, `MBRIntersects`, ellipsoidal `ST_Distance` on `SRID 4326`) combined with **JTS ordered segment projection** so passengers at intermediate locations only discover buses heading in the right direction that have not yet passed their pickup point.
3. Calculating **road-based ETAs** over remaining route segments with Caffeine caching, stop delays, and stale-GPS suppression.
4. Delivering live bus movement and trip lifecycle updates over authenticated **Spring WebSocket + STOMP** channels without exposing API keys or sensitive user data.

---

## Technology Stack

### Backend
- **Java 21** (compiled with `--release 21`) & **Spring Boot 4.2.0**
- **Spring Web MVC** & **Spring RestClient** (for Geoapify)
- **Spring Security** & **JJWT 0.12.6** (stateless JWT + rotated refresh sessions)
- **Spring Data JPA**, **Hibernate 7**, **Hibernate Spatial**, **JTS Topology Suite**
- **MySQL 8** (`SRID 4326` spatial columns & R-tree `SPATIAL INDEX`)
- **Flyway** (`V1`–`V3` schema, spatial indexes, and virtual-column uniqueness constraints)
- **Spring WebSocket + STOMP** (native WebSocket transport)
- **Spring Scheduler**, **Caffeine Cache**, **Bucket4j** (rate limiting), **Springdoc OpenAPI**
- **JUnit 6**, **Mockito**, **MockMvc**, **Testcontainers** (`mysql:8.0.46`)

### Frontend
- **React 19** (strictly `.jsx` and `.js`, no TypeScript) & **Vite 8**
- **Tailwind CSS v4** (`@tailwindcss/vite`)
- **React Router DOM**, **Axios**, **React Hook Form + Zod**, **date-fns**, **Lucide React**
- **Leaflet** & **React Leaflet v5** (Geoapify tiles via backend proxy)
- **@stomp/stompjs** (native WebSocket STOMP with auto-reconnect and token refresh)
- **Vitest**, **React Testing Library**, **Playwright**

---

## System Architecture

```text
Driver React App (.jsx)
  │  (REST + STOMP /app/trip/{tripId}/location)
  ▼
Spring Boot Modular Monolith
  ├─ SecurityFilterChain (JWT) + Bucket4j RateLimitFilter
  ├─ StompAuthChannelInterceptor (CONNECT JWT + SEND/SUBSCRIBE authorization)
  ├─ LocationService (Coordinate, accuracy, jump, sequence, session & deviation checks)
  ├─ RouteMatchingService (MySQL 8 Spatial MBRIntersects/ST_Distance + JTS segment matching)
  ├─ EtaService (Road-segment distance/duration + stop delays + Caffeine cache)
  ├─ GeoapifyService (Centralized RestClient + retries + RPS throttling + tile proxy)
  ├─ Schedulers (TrackingMonitor, TripExpiryScheduler, DataRetentionScheduler)
  ▼
MySQL 8 (Flyway-managed schema, SPATIAL indexes & virtual-column unique constraints)
  │
  ▼ (Authorized STOMP broadcasts: /topic/trip/{id}/..., /user/queue/...)
Passenger React App (.jsx)
```

---

## Driver & Passenger Workflows

### Driver Workflow
1. Sign up or log in as `DRIVER` (`/driver/signup`, `/driver/login`).
2. Grant browser GPS permission on the Driver Dashboard.
3. Register one or more buses (`/driver/buses/new`) with normalized Indian registration validation (`MP09AB1234` / `22BH1234AB`).
4. Create a route (`/driver/routes/new`) using Geoapify autocomplete or map picker, add/reorder intermediate stops, choose `FIXED_STOPS`, `FLEXIBLE_PICKUP`, or `BOTH`, preview road alternatives (`/driver/routes/preview`), and confirm the route.
5. Start a trip from the Dashboard. Virtual generated column unique constraints in MySQL 8 enforce **at most one active trip per driver and per bus**.
6. Keep `/driver/active-trip` open to stream `navigator.geolocation.watchPosition` updates every ~4–5 seconds, respond to passenger pickup requests when safely stopped, or stop/interrupt the trip.

### Passenger Workflow
1. Sign up or log in as `PASSENGER` (`/passenger/signup`, `/passenger/login`).
2. On `/passenger/dashboard`, pick your pickup point (via GPS reverse geocoding, Geoapify autocomplete, or map click) and destination.
3. View matching approaching buses on `/passenger/available-buses`, sorted by road ETA, with automatic STOMP-driven refreshes.
4. Click **Track Live** to open `/passenger/live-tracking` with live bus movement, ETA, remaining road distance, walking distance check, route progress timeline (`/passenger/trip-progress`), and pickup request actions.

---

## MySQL 8 & Spatial Database Design

Managed via Flyway migrations in `backend/src/main/resources/db/migration/`:
- `V1__create_tables.sql`: Creates `users`, `buses`, `routes`, `route_stops`, `route_segments`, `approved_pickup_points`, `approved_pickup_zones`, `trips`, `passenger_tracking_history`, `pickup_requests`, `location_history`, and `refresh_sessions` using `CHAR(36)` UUIDs, `DATETIME(6)` UTC timestamps, and `SRID 4326` geometry columns (`POINT`, `LINESTRING`, `POLYGON`, `GEOMETRY`).
- `V2__create_indexes.sql`: Creates MySQL 8 R-tree `SPATIAL INDEX`es on all `NOT NULL SRID 4326` geometry columns and B-tree indexes for trip, user, and history queries.
- `V3__add_constraints.sql`: Adds role/status `CHECK` constraints, unique `(mobile_number, role)`, unique `registration_number`, unique GPS `(trip_id, tracking_session_id, sequence_number)`, and virtual-column uniqueness constraints replacing partial unique indexes:
  - `uq_active_trip_driver` on `trips.active_driver_id` (`CASE WHEN status = 'ACTIVE' THEN driver_id ELSE NULL END`)
  - `uq_active_trip_bus` on `trips.active_bus_id` (`CASE WHEN status = 'ACTIVE' THEN bus_id ELSE NULL END`)
  - `uq_active_passenger_tracking` on `passenger_tracking_history.active_passenger_trip_key`
- `V4__fix_srid4326_axis_order.sql`: Repairs any swapped `(lat, lon)` / `(lon, lat)` geometries created before axis-order normalization.
- `V5__add_google_oauth_support.sql`: Makes `users.mobile_number` and `users.password_hash` nullable for Google-authenticated users, adds `email`, `email_verified`, `google_sub`, `auth_provider` (`LOCAL` / `GOOGLE` / `LOCAL_AND_GOOGLE`), and `avatar_url`, and enforces unique `(google_sub, role)` and `(email, role)` constraints so the same Google account can hold isolated `DRIVER` and `PASSENGER` profiles.

---

## Intelligent Route Matching Algorithm

Implemented in `RouteMatchingService.java`:
1. **MySQL 8 Spatial Candidate Filtering**: Uses `MBRIntersects` (utilizing R-tree `SPATIAL INDEX`es) and ellipsoidal `ST_Distance` (returning meters on `SRID 4326`) to retrieve only `ACTIVE` trips (`LIVE` or `DELAYED`, not `OFF_ROUTE`/`REVERSING`) whose confirmed route snapshot passes near both pickup and destination. `MySqlSrid4326GeometryJdbcType` transparently bridges JTS `(lon, lat)` and MySQL 8 `SRID 4326` `(lat, lon)` axis order.
2. **Ordered Segment Projection (Loops & Self-Intersections)**: Projects pickup and destination onto ordered `route_segments`, grouping local minima separately so loop/repeated-visit routes evaluate each visit in sequence.
3. **Direction & Passed-Pickup Validation**: Enforces `busProgress - tolerance <= pickupProgress < destinationProgress`, rejecting opposite-direction buses, destinations behind pickup, and buses that already passed the pickup.
4. **Heading-Aware Snapping**: `LocationService` penalizes segments whose bearing conflicts with the bus's travel heading (>110° difference) to prevent snapping to opposite carriageways on divided highways.
5. **Pickup Policy Validation**: Enforces served `route_stops` for `FIXED_STOPS`, and `approved_pickup_points`/`approved_pickup_zones` for `FLEXIBLE_PICKUP`, returning `CONFIRMATION_REQUIRED` when roadside safety data is insufficient or pickup lies away from designated bays.

---

## Road-Based ETA Calculation

Implemented in `EtaService.java`:
- Sums remaining road distance and baseline duration strictly across ordered `route_segments` between `busProgressMeters` and `pickupProgressMeters` (and `destinationProgressMeters`).
- Adds planned `estimatedStopDurationSeconds` for intermediate stops ahead of the bus.
- Blends road profile speed with observed live speed without dividing by zero when stationary (`speed == 0`), displaying stationary warnings when stopped.
- Suppresses ETA (`ETA unavailable`) when `trackingStatus == UNAVAILABLE`, `OFF_ROUTE`, `REVERSING`, or GPS accuracy exceeds `maxAccuracyMeters`, and marks ETA uncertain when `DELAYED`.
- Cached in Caffeine (`etaCache`, 45s TTL, bucketed by 50m progress increments).

---

## Spring Security & JWT Authentication

- **Access Tokens**: Short-lived HMAC-SHA JWT (`15m` default) validated by `JwtAuthenticationFilter`.
- **Google OAuth 2.0 (OpenID Connect)**: Stateless Sign In With Google via `@react-oauth/google` + server-side ID token verification (`POST /api/v1/auth/google` using `NimbusGoogleTokenVerifier` against Google's JWKS URI), issuing the exact same access JWT + rotated refresh token + `rt_refresh` HttpOnly cookie. When `GOOGLE_CLIENT_ID` is unset, local authentication keeps working normally (`POST /api/v1/auth/google` returns `503 GOOGLE_OAUTH_NOT_CONFIGURED` and the frontend hides the Google button).
- **Refresh Sessions**: Opaque cryptographically random tokens stored as **SHA-256 hashes** in `refresh_sessions`, rotated on `/api/v1/auth/refresh`, with automatic full-family revocation if token reuse is detected.
- **Role Isolation**: `DRIVER` and `PASSENGER` routes and STOMP commands are strictly segregated. Driver mobile numbers, email addresses, and Google subject IDs are never returned to passengers.
- **OTP Flag**: Controlled via `OTP_ENABLED=false` (default). When disabled, mobile numbers are honestly recorded as `mobileVerified=false` (`UNVERIFIED`), and mobile-only password recovery is disabled (`501 OTP_DISABLED`).

---

## REST API Reference

Base prefix: `/api/v1`

- **Auth**: `POST /auth/register`, `POST /auth/login`, `POST /auth/google`, `POST /auth/refresh`, `POST /auth/logout`, `GET /auth/me`, `PATCH /auth/profile`, `PATCH /auth/change-password`, `POST /auth/otp/{send,verify}`, `POST /auth/{forgot-password,reset-password}`
- **Buses (DRIVER)**: `POST /buses`, `GET /buses/my-buses`, `GET /buses/{id}`, `PATCH /buses/{id}`, `DELETE /buses/{id}`
- **Routes (DRIVER)**: `POST /routes/preview`, `POST /routes`, `GET /routes/my-routes`, `GET /routes/{id}`, `PATCH /routes/{id}`, `POST /routes/{id}/confirm`, `DELETE /routes/{id}`
- **Trips (DRIVER)**: `POST /trips/start`, `GET /trips/active`, `GET /trips/history`, `GET /trips/{id}`, `POST /trips/{id}/stop`, `POST /trips/{id}/interrupt`, `POST /trips/{id}/update-route`, `POST /trips/{id}/location`
- **Passenger (PASSENGER)**: `POST /passenger/search`, `POST /passenger/tracking/start`, `GET /passenger/tracking/active`, `POST /passenger/tracking/{id}/stop`, `GET /passenger/history`, `GET /passenger/history/{id}`, `DELETE /passenger/history/{id}`
- **Pickup Requests**: `POST /pickup-requests`, `GET /pickup-requests/my-requests`, `PATCH /pickup-requests/{id}/respond`, `PATCH /pickup-requests/{id}/cancel`
- **Locations (Geoapify Proxy)**: `GET /locations/autocomplete`, `GET /locations/geocode`, `GET /locations/reverse`, `GET /locations/places`, `POST /locations/route`, `POST /locations/walking-route`, `GET /locations/tiles/{z}/{x}/{y}.png`
- **System**: `GET /actuator/health`, `GET /v3/api-docs`, `GET /swagger-ui/index.html`

---

## WebSocket & STOMP Destinations

Endpoint: `/ws` (native WebSocket, JWT passed in STOMP `CONNECT` `Authorization: Bearer <token>` header — never in query parameters).

- **Client → Server (`/app`)**:
  - `/app/trip/{tripId}/location` *(DRIVER owner only)*
  - `/app/trip/{tripId}/sync` *(DRIVER owner only)*
  - `/app/pickup/request` *(PASSENGER only)*
  - `/app/pickup/respond` *(DRIVER only)*
- **Server → Client**:
  - `/topic/trip/{tripId}/location`
  - `/topic/trip/{tripId}/status`
  - `/topic/trip/{tripId}/route`
  - `/topic/trip/{tripId}/tracking-status`
  - `/user/queue/search-updates`
  - `/user/queue/pickup-requests`
  - `/user/queue/errors`

---

## Geoapify Configuration & Quota Protection

Geoapify is accessed exclusively through `GeoapifyService.java` using `GEOAPIFY_API_KEY`:
- Never exposes the API key to browser source code (map tiles are served through `/api/v1/locations/tiles/{z}/{x}/{y}.png` with Caffeine caching).
- Protects the Geoapify free-tier quota (**3,000 credits/day**, ~5 RPS) using Bucket4j rate limiting, frontend autocomplete debouncing (350ms), Caffeine caching for autocomplete/geocoding/routing/tiles, and zero Geoapify calls during GPS updates.

---

## Environment Variables

Copy `backend/.env.example` and `frontend/.env.example` and supply real environment variables via your IDE, OS, Docker Compose, or hosting dashboard (Spring Boot does not auto-load `.env` files by default).

- Backend: `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `JWT_SECRET`, `GEOAPIFY_API_KEY`, `GOOGLE_CLIENT_ID`, `FRONTEND_URL`, `CORS_ALLOWED_ORIGINS`, `OTP_ENABLED`
- Frontend: `VITE_API_BASE_URL`, `VITE_WS_URL`, `VITE_APP_NAME`, `VITE_GOOGLE_CLIENT_ID`

---

## Local Development & Docker Setup

### 1. Using Docker Compose (MySQL 8 + Backend)
```bash
docker compose up --build
```

### 2. Running Backend Locally
Ensure MySQL 8.0+ is running on port `3306` (`transport_db` is auto-created if `createDatabaseIfNotExist=true`), configure `DATABASE_PASSWORD` (and `GEOAPIFY_API_KEY`) in your environment variables, and run:
```bash
cd backend
./mvnw spring-boot:run
```

### 3. Running Frontend Locally
```bash
cd frontend
npm install
npm run dev
```

### 4. Google OAuth 2.0 Setup (Optional)
Google Sign-In / Sign-Up degrades gracefully when omitted. To enable it:
1. Open [Google Cloud Console → APIs & Services → Credentials](https://console.cloud.google.com/apis/credentials) and configure the **OAuth consent screen**.
2. Create an **OAuth client ID** of type **Web application**.
3. Under **Authorized JavaScript origins**, add your frontend origins (for example `http://localhost:5173` for local Vite dev, and your deployed Vercel HTTPS origin in production). Authorized redirect URIs are not needed because `@react-oauth/google` verifies ID tokens via `POST /api/v1/auth/google`.
4. Set the **same** Client ID in both `GOOGLE_CLIENT_ID` (backend) and `VITE_GOOGLE_CLIENT_ID` (frontend, e.g. `frontend/.env.local`).

---

## Testing

### Backend Tests & Production Build
```bash
cd backend
./mvnw test
./mvnw package -DskipTests
```
*(Note: `MysqlSpatialIntegrationTest` uses Testcontainers `mysql:8.0.46` and automatically skips if Docker is unavailable in the local environment.)*

### Frontend Lint, Unit Tests, E2E & Production Build
```bash
cd frontend
npm run lint
npm test
npm run build
```

---

## Deployment Guide

- **MySQL 8 Database**: Use MySQL 8.0+ with `useSSL=true` in production (`jdbc:mysql://<host>:3306/transport_db?useSSL=true&serverTimezone=UTC`).
- **Backend (Render via Docker)**: Deploy `backend/Dockerfile` with `SPRING_PROFILES_ACTIVE=prod`, `SWAGGER_ENABLED=false`, strong `JWT_SECRET`, `GEOAPIFY_API_KEY`, and `CORS_ALLOWED_ORIGINS` set to your Vercel domain.
- **Frontend (Vercel)**: Set Root Directory to `frontend`, configure `VITE_API_BASE_URL` (`https://...`) and `VITE_WS_URL` (`wss://...`). `frontend/vercel.json` handles React Router SPA rewrites.

---

## Security Considerations & Known Limitations

- **Browser Background GPS Limitation**: Web browsers suspend `navigator.geolocation.watchPosition` when a mobile phone is locked, minimized, or battery-restricted. Drivers must keep the Active Trip screen foregrounded; an Android foreground service is recommended for future native mobile support.
- **Vehicle Ownership Verification**: Registration validation confirms Indian plate format only (`OWNERSHIP_UNVERIFIED`); genuine ownership requires external Vahan/RTO integration.
- **OTP & SMS Costs**: `OTP_ENABLED=false` avoids unconfigured/fake SMS verification; enabling OTP in production requires integrating a paid SMS provider.
- **Geoapify Free-Tier Quota**: Limited to 3,000 shared credits/day; heavy map tile or routing traffic requires upgrading the Geoapify plan or self-hosting tiles.
- **Free Hosting Cold Starts**: Free-tier services (e.g., Render free tier) sleep after inactivity and drop in-memory WebSocket connections; active trips persist in MySQL 8 and recover automatically on restart, requiring fresh driver GPS pings before returning to `LIVE`.
- **Spatial Matching Uncertainty**: In multi-level flyovers or tight parallel service roads without elevation data, flexible roadside pickups return `CONFIRMATION_REQUIRED` rather than guaranteeing boarding.
