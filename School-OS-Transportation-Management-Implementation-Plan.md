# School OS — Transportation Management Implementation Plan

**Status:** Planning baseline only; not implementation approval  
**Depends on:** School-OS-Hostel-and-Transportation-Integration-Architecture.md

## 1. Summary

The repository assessment found no existing fleet, route, trip, passenger manifest, GPS telemetry or student transport allocation domain. This plan proposes a new module for school-owned and contracted services, individual driver/attendant accounts, student allocations, trip operations, QR passenger verification, hybrid GPS, vehicle safety and parent communication.

Reuse School OS tenant/branch context, permission-code RBAC, student/linked-parent records, existing student ID-card QR identity, Gate boundaries, notifications, audit, files, reports and Finance. Do not confuse GPS with passenger proof or Gate with a passenger manifest.

## 2. Confirmed decisions

- Support school-owned and contracted buses.
- Support driver mobile-phone GPS and dedicated GPS devices installed in buses.
- Use configurable periodic GPS updates, more frequent when needed; exact default/adaptive rules remain to be specified.
- Use existing student ID-card QR identity for passenger verification, with authorised manual exceptions.
- Every driver and attendant, school-employed or contracted, has an individual School OS account using existing role-based permissions.
- Driver/attendant permissions are narrow and assignment-scoped.
- Organisation and branch independently configure availability.
- No student login accounts; parents access linked children only.
- Gate remains authoritative for physical school-boundary movement and pickup/dismissal.

## 3. Goals and exclusions

Goals: manage providers/fleet/documents/inspections; individual driver/attendant accounts; routes/stops/schedules; effective-dated student allocations; actual trips/manifests; QR/manual passenger events; both GPS source types; safety/maintenance; linked-parent information; existing Finance integration.

Exclusions: replacing Gate, dismissal, pickup or academic attendance; QR identity alone authorizing boarding; GPS/geofence proving passenger boarding/drop-off; trip completion proving every passenger is accounted for; separate payment ledger; choosing/procuring GPS vendor now; indefinite location retention; treating offline scans as accepted before reconciliation.

## 4. Roles, permissions and account lifecycle

Add transport-specific permission families (names illustrative): fleet/vehicle management; provider/contract management; driver/attendant administration and assignment; routes/stops; student allocations; trip lifecycle; passenger QR events; manual exceptions; GPS configuration/diagnostics; inspections/maintenance/safety; reports/exports; parent self-service.

Each driver/attendant has an individual account; shared bus logins are not permitted. Operational action requires:
1. authenticated individual account;
2. correct tenant and branch;
3. required permission;
4. provider/branch scope;
5. current assignment to trip/vehicle;
6. valid trip state and operation window.

Permission alone is insufficient. Ended contract/assignment or disabled account revokes operational access. Temporary replacement is time-bounded, reasoned and audited.

Store required licence/qualification type, issuing jurisdiction, protected identifier, issue/expiry, verification status and documents. Expired/unverified mandatory credentials block assignment under policy. Restrict identity documents.

## 5. Functional requirements

### 5.1 Fleet and providers

Support school-owned vehicles and contracted provider organisations/vehicles. Provider contracts include dates, service scope, branches, service levels and approved documents. Vehicle details include registration, VIN/chassis reference, make/model, type, capacity, accessibility, fuel/energy type and status. Track insurance, roadworthiness, permits, inspections, maintenance, GPS device association and status history.

A vehicle failing mandatory safety checks or out of service cannot be assigned to a new trip. Replacement vehicle requires explicit assignment and capacity revalidation. Leased subtype may be considered later, not assumed for initial release.

### 5.2 Routes, stops and schedules

A reusable route is distinct from an actual trip. Route definition includes branch/provider ownership, name/code, ordered stops and location, direction, planned times, school calendar, service days, holidays, service windows, capacity constraints, vehicle type and effective dates/revision history.

Route revisions must not silently rewrite historical trips. A trip snapshots the route/stop revision used.

### 5.3 Student transport allocation

Record student, organisation/branch, provider/service, route, pickup and drop-off stops (may differ), direction, service days, AM/PM independently, one-way/AM-only/PM-only/round-trip pattern, effective dates, guardian arrangements, authorised contacts where relevant, temporary changes, requester/approver, status and history.

Rules:
- Support different pickup/drop-off stops.
- Future changes do not rewrite past manifests.
- Enforce route/vehicle capacity transactionally; recommended default is block over-capacity.
- Validate allocation for trip date, direction and stop.
- Parent request does not itself change allocation.
- Temporary exceptions are time-bounded and audited.

### 5.4 Trips and manifests

A trip is an actual execution of a route. Record route revision, branch/date/direction/service window, vehicle, GPS device(s), driver/attendants, planned/actual start/end, status, exceptions, closure reason and manifest snapshot/reconciliation status.

Passenger states include Expected, Boarded, Not boarded/absent at stop, Approved alternate stop, Dropped off, Awaiting authorised handover and Exception/unresolved.

A trip cannot be normally reconciled while an expected passenger is unexplained. Emergency closure, if approved later, is a separate privileged, reasoned and audited outcome. Duplicate scans are idempotent.

### 5.5 QR passenger verification

Reuse existing card identity resolution but implement Transport-specific server authorization. Validate active student/card; tenant/branch; active allocation for trip/date/direction; manifest membership; allowed stop/location; event type; trip state; vehicle and operator assignments; event order and duplicate/replay protection.

Record actor, trip, vehicle, stop, direction, event type, server and capture timestamps, source/device and idempotency key.

### 5.6 Manual exceptions

Required for damaged/unavailable card, camera failure or approved exception. Separate permission from ordinary scanning. Require reason code, note, approved student-identification process, actor/time/trip/stop/direction and audit. Never use student ID alone as authentication. Consider second-person confirmation for high-risk exceptions; policy remains open. Preserve failed scan context when available. Never silently convert manual override to a normal QR event.

### 5.7 Hybrid GPS tracking

Two sources:
1. Driver mobile phone through School OS mobile app.
2. Dedicated GPS tracker installed in the bus.

Both feed a provider-independent telemetry ingestion layer. A vehicle may have one or both configured. Device-to-vehicle assignment and effective dates are audited.

Each sample should record source/device, vehicle, trip association where known, coordinates, accuracy, supplied speed/heading, event and receive timestamps, and quality/staleness indicators. Authenticate device ingestion; validate coordinates, timestamps, replay and impossible jumps. Detect missing, stale and conflicting sources.

Use configurable periodic reporting, more frequent during active movement or safety-relevant situations and reduced when appropriate for battery/data. Exact defaults and adaptive thresholds are set after pilot testing.

GPS/geofence may indicate vehicle arrival/departure at a stop or school. It never proves a student boarded, was dropped off or crossed Gate. QR or authorised manual passenger events remain authoritative.

### 5.8 Safety and exceptions

Support pre-trip inspections, vehicle roadworthiness, driver credential checks, delay, route deviation, breakdown, emergency, replacement driver/attendant/vehicle, incident and follow-up. Unsafe vehicle or invalid mandatory credential blocks trip start unless a separately designed emergency process is approved. Do not invent a bypass.

### 5.9 Dashboards and reports

Dashboard: active trips; vehicles in service/unavailable/due inspection; driver/attendant assignments and credential warnings; route/seat capacity; expected/boarded/not-boarded/dropped/unresolved passengers; stale GPS sources and last update; incidents/maintenance.

Reports: fleet compliance; provider/contract performance; route utilisation; allocation history; trip and passenger reconciliation; manual overrides; GPS coverage/source quality/retention; maintenance/safety; audit/export.

## 6. Parent portal

Linked-child only: current service, approved pickup/drop-off stops, effective dates/service days, approved changes/history, configured boarding/drop-off notifications, trip status and appropriately limited location if enabled, delay/emergency notices.

Do not expose other students, full manifests, driver personal documents, internal incident narratives or unrestricted live tracking. Decide whether parents see live location, stop ETA or milestone notifications after privacy and safety review.

## 7. Logical data model

Proposed entities:
- TransportModuleSettings (organisation/branch).
- TransportProvider, ProviderContract.
- Vehicle, VehicleDocument, VehicleInspection, VehicleMaintenance.
- GPSDevice, VehicleDeviceAssignment.
- Driver/Attendant transport profile and credential records linked to individual School OS user accounts.
- TransportStaffAssignment (provider, branch, vehicle, trip, effective dates).
- Route, RouteRevision, RouteStop, RouteSchedule, ServiceCalendar.
- StudentTransportAllocation and history.
- Trip, TripRouteSnapshot, TripStaffAssignment, TripVehicleAssignment.
- PassengerManifest, ManifestEntry snapshot, PassengerEvent, ManualPassengerException.
- VehicleTelemetrySample, TelemetrySourceHealth.
- TransportIncident/Breakdown.
- Domain event/outbox and idempotency/sync records.

Use composite organisation/branch/provider constraints, effective dates, scoped external IDs and transactional capacity enforcement. Preserve event history rather than only mutable status.

## 8. Backend/API plan

Create a dedicated Transportation domain package. Controllers cover providers, fleet, credentials, routes, allocations, trips, passenger events, telemetry, maintenance, incidents and reports. Services own state transitions/transactions; repositories enforce tenant/branch/provider/resource scope; permission evaluator checks permission and current assignment; telemetry ingestion is isolated and device-authenticated; domain events publish after commit; passenger event idempotency is durable; parent APIs use linked-child authorization.

Illustrative API families:
- /transport/settings
- /transport/providers
- /transport/vehicles and inspections
- /transport/staff and assignments
- /transport/routes and stops
- /transport/student-allocations
- /transport/trips and manifests
- /transport/trips/{id}/passenger-events
- /transport/telemetry (device-authenticated)
- /transport/incidents, /transport/maintenance, /transport/reports
- Parent-scoped routes following existing conventions.

Final routes, DTOs and authentication require OpenAPI review. GPS device secrets must not be placed in browser/mobile configuration.

## 9. Web application

Show navigation only when entitlement, effective module enablement, branch and permissions allow it.

Screens: overview; providers/contracts; fleet/vehicle details; driver/attendant accounts and assignments; credentials/compliance; routes/stops/schedules; student allocations/approvals; trip planning; live operations/manifests; passenger exceptions; GPS map/source health/history; maintenance/incidents; reports/settings.

Driver/attendant users see assigned operations only, not the full student directory or general administration.

## 10. Mobile application

Add Transportation features following Kotlin Multiplatform architecture:
- Driver/attendant home with assigned trips only.
- Pre-trip checks and trip actions.
- QR boarding/drop-off with server validation.
- Permissioned manual exceptions.
- Driver-phone GPS with clear permission/consent and active-trip lifecycle.
- Manifest and passenger reconciliation.
- Delay/breakdown/incident reporting.

Start online-first. Existing scanner duplicate suppression is a UI aid, not durable replay protection. Offline passenger events require separate threat model and reconciliation.

## 11. GPS architecture, source conflicts and privacy

Define provider-independent telemetry contract. Dedicated device adapters may be needed. Driver phone uses authenticated School OS app identity and registered device. Dedicated tracker uses device-specific credentials, rotation/revocation and vehicle assignment.

Do not assume one source is always correct. Derive display position using documented freshness, accuracy, source health, plausible movement and vehicle/trip association. When sources disagree beyond thresholds, flag conflict and show source/time/accuracy rather than silently choosing. Preserve raw samples subject to retention.

Pilot measurements: phone battery/data; device data plan/protocol limits; ingestion/storage throughput; map freshness; GPS accuracy; urban/low-signal behaviour; offline buffering.

Define who can view live/history, parent granularity, retention, exports and access logs. Do not retain precise location indefinitely by default.

## 12. Finance, notifications and Gate

Finance reuses existing bills, payments, receipts and adjustments. Define recurring cadence, route/service pricing, one-way pricing, temporary allocation proration, mid-period changes, refunds and cancellation. Use stable source references to prevent duplicate charges. Do not automatically suspend safe passenger handling due to overdue payment absent an approved policy.

Potential notifications: allocation approved/changed; trip started/delayed; child boarded/dropped; missed pickup; alternate stop; breakdown; trip completed; action required. Notifications are not authoritative event records.

Gate remains physical school-boundary and pickup authority. Bus geofence does not record student arrival. Bus drop-off scan does not automatically create Gate arrival unless a deliberate verified integration links them. Transport cannot bypass dismissal/pickup authorization.

## 13. Offline capture and reconciliation

Offline QR is high risk because allocations, trip state and staff assignment may change while disconnected. Before enabling, define:
- allowed event types and offline scope;
- signed/time-bounded trip/manifest snapshot and device binding;
- allocation snapshot validity/revocation handling;
- secure local storage;
- unique IDs and anti-replay;
- ordering and clock-skew rules;
- server revalidation;
- accepted, duplicate, rejected or review outcomes;
- conflict resolution and supervisor workflow;
- local data retention/deletion.

Recommended initial release: online-only passenger verification with clear connectivity failure handling. Offline is later, after threat modelling and pilot evidence.

## 14. Validation and security

- Reject cross-tenant/branch/provider/vehicle references.
- Require permission and current driver/attendant assignment.
- Block unsafe vehicles and expired mandatory credentials.
- Validate allocation dates, direction, days, route and stop.
- Enforce seat capacity transactionally.
- Preserve manifest snapshots.
- QR identity alone never authorizes passenger event.
- Enforce trip state and passenger event ordering.
- Reject duplicate/replayed scans idempotently.
- Permission, reason and audit for manual exceptions.
- Authenticate GPS devices; validate binding, freshness and replay.
- GPS cannot mutate passenger state.
- Trip cannot normally reconcile with unexplained passengers.
- Enforce linked-child access, report/export scope and location access audit.

## 15. Migration and deployment

Additive migrations only. Finalise schema, composite constraints, indexes, permission codes, device secret lifecycle and telemetry security. Test fresh install and upgrade on disposable PostgreSQL matching deployed major version. Test capacity races, duplicate scans and reconciliation. Deploy disabled by default. Pilot small fleet with QR/manual operations; add driver-phone GPS and one dedicated-device adapter; tune reporting and retention from observed load. Expand only after acceptance.

No live migration, hardware procurement or production enablement is authorised.

## 16. Test strategy

Unit tests for route/allocation/trip/passenger state machines; tenant/branch/provider isolation; permission and assignment revocation; account lifecycle; credential/vehicle safety blocks; capacity concurrency; manifest snapshots; QR authorization/duplicate/replay/order; manual exception audit; GPS device authentication/source conflict/stale/replay/impossible movement; GPS/passenger non-equivalence; parent privacy; Finance idempotency/proration/reversal; notification privacy; mobile scanner/phone GPS lifecycle; offline reconciliation only after approval; disposable DB migration tests.

## 17. Phased implementation proposal

- **T0 — Decisions/contracts:** enablement, permissions, provider boundaries, privacy, GPS security, Finance and offline.
- **T1 — Fleet/personnel:** providers, vehicles, documents, individual driver/attendant accounts, scoped assignments and inspections.
- **T2 — Routes/allocations:** revisions, stops, schedules, directions and effective-dated student allocations.
- **T3 — Trip/passenger operations:** trip snapshots, manifests, online QR, manual exceptions and reconciliation.
- **T4 — GPS:** driver-phone GPS, telemetry abstraction, device registry, one dedicated-device adapter, source health and history.
- **T5 — Safety/operations:** maintenance, incidents, replacements and reports.
- **T6 — Parent/Finance/notifications:** after core passenger workflows stabilize.
- **T7 — Offline/scale:** only after security design and pilot.

## 18. Acceptance criteria

- School-owned and contracted services supported.
- Drivers/attendants have individual least-privilege accounts.
- Operational access requires permission and active assignment.
- Vehicle/driver compliance gates assignment/start.
- Historical route revisions and trip snapshots remain stable.
- Allocations support AM/PM, one-way, temporary and different stops.
- Manifest reflects allocations applicable to trip.
- QR server validates student, allocation, trip, stop, direction, actor and duplicate status.
- Manual exceptions are permissioned, reasoned and audited.
- Both phone and dedicated GPS feed vehicle tracking.
- GPS interval configurable/adaptive; source health/conflicts visible.
- GPS never marks passengers boarded/dropped.
- Trip cannot normally reconcile with unexplained passengers.
- Parent sees only approved linked-child information.
- Gate remains physical movement authority.
- Finance uses existing records and idempotent references.
- Tenant/branch/provider/resource tests pass.

## 19. Open decisions

1. Enablement precedence and wind-down.
2. Exact permission codes/default grants.
3. Provider onboarding and who provisions contracted accounts.
4. Driver/attendant identity verification and provisioning.
5. Credential types and jurisdiction validation.
6. Vehicle types/capacity/replacement rules.
7. Parent live location versus milestone/ETA.
8. GPS vendor/protocol, device provisioning, authentication and source precedence.
9. Default interval, adaptive thresholds, retention and data budget.
10. Geofence configuration and accuracy.
11. Offline QR and secure reconciliation.
12. Finance pricing/cadence/proration/unpaid-service policy.
13. Emergency trip closure and passenger handover.
14. Gate event references for bus arrival/departure.

## 20. Boundary

Plan only. No code, migrations, runtime data, builds, commits to main, pushes to main, hardware procurement or deployments are authorised.
