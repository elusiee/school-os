# School OS Scanner Phase 7 — Physical Acceptance Test Plan

**Status: PREPARATION ONLY — ALL PHYSICAL ACCEPTANCE CASES NOT TESTED**

This plan is for later acceptance of standard USB and Bluetooth HID QR
scanners in the existing Gate, attendance, examination and Library
workflows. No scanner model has been verified by this document. Do not
record a pass until a real device has completed the test on the named
host and app/browser version.

## 1. Supported hardware requirements

Select scanners that meet all of these requirements:

- USB or Bluetooth connection, as applicable.
- Standard USB HID or Bluetooth HID **keyboard-emulation** mode. The
  scanner must type decoded content into the currently focused School OS
  scan field without a vendor driver, vendor SDK or proprietary runtime.
- A 2D imaging engine that explicitly decodes **QR Code**. Confirm that
  the model can read the existing School OS student ID card QR at the
  card's normal print size and contrast.
- Configurable suffix: Enter, Tab or none. Record the programmed suffix
  and keyboard layout for each acceptance run.
- For Bluetooth models, OS-level pairing and recovery after temporary
  loss of connection; no vendor-specific reconnection workflow may be
  assumed.

### Symbology and connection distinctions

- **1D barcode:** a linear set of bars, such as Code 128 or EAN. A 1D-only
  reader cannot decode the School OS QR card.
- **2D QR-capable reader:** an imaging scanner that captures a 2D symbol.
  “2D” marketing alone is insufficient; verify QR Code support in the
  manufacturer's documentation. No School OS 1D student-card format is
  approved by this plan.
- **HID keyboard emulation:** the operating system reports decoded
  characters and the configured terminator as keyboard input. HID
  describes the input interface, not the scanner's decoding capability,
  transport, identity or authorization.
- **Proprietary driver/software:** a scanner that needs a vendor driver,
  SDK, service, browser extension or app to type its result is outside
  the standard-HID acceptance scope. Do not install such software or
  treat such a model as compatible without separate approval.

No manufacturer/model claim is made here. Keep the manufacturer data
sheet and the completed physical test evidence with the test record.

## 2. Current application readiness

### Shared scan processing

The web TypeScript coordinator and KMP coordinator both support
Enter/CR/LF, Tab and no-suffix framing, bounded input, malformed and
incomplete-frame handling, duplicate/in-flight suppression, retry/reset
and disposal. The default no-suffix idle timeout and duplicate window
are 750 ms. These are software behaviors; they do not prove physical
scanner timing or reliability.

The web `HidScanInput` is a visible, labeled, dedicated text field. It
captures only while focused; focus loss clears a partial web frame.
Enter/Tab are handled in that field, and Tab remains ordinary navigation
when the field is empty. The mobile `HidScanInput` is also a visible
focused input control. Camera adapters remain separate from HID input
and submit through the same module coordinator where integrated.
Browser focus is controlled by the active page and user interaction:
tab switches, dialogs, navigation or another control taking focus can
stop delivery to the scan field. The page cannot focus a disconnected
scanner or recover keystrokes delivered to another application.

**Suffix limitation:** the shared coordinator/input control can be
configured for the three suffix modes, but inspected module integrations
currently use Enter. No operator-facing per-workflow suffix preference
was found. For initial module acceptance, configure each physical
scanner to Enter. Tab/no-suffix hardware cases require a matching
application configuration; do not mark those cases pass merely because
the shared coordinator unit tests cover those modes. With no-suffix
framing, the idle timeout frames any nonempty buffered input; it does not
prove that a scanner sent the complete intended value. A partial stream
must be rejected by the module's exact validation and must not produce a
successful result. Because Library also permits scoped admission-number
lookup, do not accept no-suffix Library operation unless truncated-input
testing demonstrates that a partial frame cannot select an unintended
borrower.

### Web workflows

- **Gate:** existing web camera and HID inputs use Gate's scan
  processing/validation path. Arrival/departure and pickup remain
  distinct operations. Legacy `GATE:<studentId>` remains an existing
  lookup/reference path, not proof of an official card token.
- **Attendance:** the web workflow has HID scanning (no camera scanner
  was found in this web page). It resolves against the selected roster
  and highlights a match; the scan does not mark or save attendance.
- **Examination:** web HID/manual token input reaches the sitting-scoped
  identity preview. Invigilator confirmation/rejection and the separate
  one-time candidate access-code step remain required; this web page has
  no camera scanner.
- **Library:** the web issue dialog has camera and HID inputs that
  resolve/select a borrower. Issue and return remain explicit separate
  actions.

### Mobile workflows

- Gate, attendance, examination and Library camera/HID input converge on
  their respective module scan/resolution paths. Mobile camera decoding
  remains QR-based and uses the existing Android/iOS camera
  implementations.
- Attendance scan resolution highlights/identifies a roster student; it
  does not alter marks or submit the register.
- Examination scanning presents sitting-scoped identity preview; it does
  not replace explicit invigilator review or the separate access code.
- Library scanning resolves/selects a borrower only; it does not issue
  or return a book.
- Workflow/context changes and component/ViewModel disposal clear
  transient scan state or cancel the consumer-owned work as implemented.
  Validate focus restoration after every modal, route, context change,
  camera/HID switch and OS-level keyboard dismissal on actual devices.

### Platform and input limitations to verify

- HID source labels (`USB`, `Bluetooth`, `unknown`) are caller-supplied
  diagnostic metadata. The browser/app cannot prove which physical
  keyboard generated keystrokes, whether it is a scanner, or whether
  two physical scanners are connected.
- Browser HID relies on the explicit scan field retaining focus.
  Browsers do not provide this app with a general Bluetooth/USB scanner
  connection status. Camera permissions, secure-context requirements
  and `BarcodeDetector` support vary by browser. No WebUSB/Web Bluetooth
  API is used for keyboard-wedge input.
- Android Bluetooth HID is delivered as keyboard input after OS pairing;
  actual focus, keyboard-layout, IME/soft-keyboard interaction and
  reconnect behavior can vary by Android version, device vendor and
  scanner firmware. USB HID additionally depends on USB-host/OTG and the
  phone/tablet connector and adapter.
- iOS Bluetooth HID pairing is OS-managed. Wired scanner support depends
  on the iPhone/iPad model, connector/adapter and OS keyboard behavior.
  Validate the exact supported iOS device/app build before claiming
  compatibility.
- Disconnect is not a scanner event available to these workflows. An
  interrupted frame must time out/be cleared or fail validation; after
  reconnect, an operator may need to restore focus and retry. There is
  no app-level guarantee of automatic reconnection or scanner status.
- Multiple scanners are not individually identified. Test sequential
  use through the same focused field. Concurrent scanners can interleave
  keystrokes and are not an accepted operating mode unless separately
  tested and approved.
- A normal keyboard can enter text in the focused scan field. It can
  therefore imitate HID input; outside that field it must not be
  intercepted. Even a well-formed identifier is not student
  authentication. Existing backend permissions, tenant/branch scope,
  token validation, eligibility and module confirmation remain
  authoritative.

## 3. Test procedure and evidence

1. Use a non-production test tenant, authorized staff accounts and
   active-branch context. Prepare one active test student card, an
   invalid/unknown identifier, an out-of-scope student, an eligible
   examination sitting/candidate, a distinct one-time candidate access
   code, and a Library test item. Ensure all are approved test data.
2. Record host device model, OS version, browser/app version, scanner
   make/model, firmware, 1D/2D and QR capability, connection type,
   keyboard layout and programmed suffix. Retain the manufacturer's
   QR/HID documentation; it does not substitute for a passing test.
3. Configure the scanner suffix to Enter for current module pages.
   Verify the suffix shown/recorded matches the application's configured
   suffix before scanning. For Tab/no-suffix rows, first provide a
   matching app configuration through an approved release; current
   inspected module pages do not expose an operator suffix selector.
4. For each module, scan the **same test card** using the phone-camera
   path where that workflow/platform has one, then using the physical
   HID scanner. Compare the resolved student and expected workflow
   outcome, not the source metadata. Run each USB and Bluetooth case
   separately on each target host/device. Duplicate the matrix row for
   every host/scanner/firmware/configuration combination.
5. Before and after each scan, verify the expected module action,
   permission and scope. Inspect the UI and approved audit evidence;
   never copy raw student QR tokens into issue trackers, logs,
   screenshots or general test notes. Store evidence in the approved
   restricted test location and redact identifiers.
6. Exercise rapid repeated scans, partial input, focus loss and
   disconnect/reconnect. Confirm the UI gives a recoverable error or
   asks for a safe retry and does not report a successful result from an
   incomplete frame.
7. Any mismatch, unexpected transaction, cross-tenant/branch result,
   credential bypass, mixed frame, or unexplained duplicate is a
   **fail**. Stop that workflow/host combination, preserve redacted
   evidence and report it for triage; do not work around it by weakening
   server validation or changing a business action.

### Result values

- `NOT TESTED`: default for this plan; no physical scanner acceptance
  has been executed.
- `PASS`: every expected result was observed on the named device/OS,
  scanner/firmware, connection, configuration and app/browser version;
  evidence is recorded.
- `FAIL`: an expected result was not met or a safety/security criterion
  was violated.
- `BLOCKED`: execution could not safely proceed (for example, required
  suffix configuration is not exposed). Record the reason; do not
  convert this to pass.

## 4. Physical acceptance matrix

Every row below starts as **NOT TESTED**. For every execution, fill in
the device/OS, scanner model/firmware, suffix/configuration, actual
result and evidence columns. Do not replace `NOT TESTED` with a
simulated keyboard result, unit test result or camera mock. Repeat rows
per supported host/browser/app combination.

| Test ID | Device and OS | Connection and scanner model | Scanner config/suffix | Workflow and expected result | Actual result | Pass/fail | Evidence / notes |
|---|---|---|---|---|---|---|---|
| FRM-USB-ENTER | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter; record layout/firmware | Focused field accepts one complete scan and consumes Enter without submitting an unrelated form. | NOT TESTED | NOT TESTED | No hardware evidence |
| FRM-BT-ENTER | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter; record layout/firmware | Same framing behavior after OS pairing; no unrelated form submission. | NOT TESTED | NOT TESTED | No hardware evidence |
| FRM-USB-TAB | NOT TESTED | USB HID 2D QR; model NOT TESTED | Tab | Only pass with matching app suffix configuration; terminator is consumed for a nonempty frame and does not navigate away. | NOT TESTED | NOT TESTED | Current module pages have no suffix selector |
| FRM-BT-TAB | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Tab | Same as FRM-USB-TAB, after pairing. | NOT TESTED | NOT TESTED | Current module pages have no suffix selector |
| FRM-USB-NONE | NOT TESTED | USB HID 2D QR; model NOT TESTED | No suffix | Only pass with matching app configuration; idle completion accepts a complete payload and incomplete/truncated input is rejected. | NOT TESTED | NOT TESTED | Current module pages have no suffix selector |
| FRM-BT-NONE | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | No suffix | Same as FRM-USB-NONE, after pairing. | NOT TESTED | NOT TESTED | Current module pages have no suffix selector |
| FRM-USB-PARTIAL | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter | Interrupt a frame and move focus away; partial payload is cleared/rejected, never reported as a successful scan; refocus and retry safely. | NOT TESTED | NOT TESTED | No hardware evidence |
| FRM-BT-PARTIAL | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter | Same partial-frame/focus-loss checks as FRM-USB-PARTIAL. | NOT TESTED | NOT TESTED | No hardware evidence |
| LIFE-USB-DISPOSE | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter | Close/navigate away while partial input or validation is pending; disposed workflow does not accept a late result or trigger a stale action; reopen and refocus safely. | NOT TESTED | NOT TESTED | No hardware evidence |
| LIFE-BT-DISPOSE | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter | Same disposal and late-result checks as LIFE-USB-DISPOSE after pairing. | NOT TESTED | NOT TESTED | No hardware evidence |
| KEY-OUTSIDE-FIELD | NOT TESTED | USB or Bluetooth HID keyboard; model NOT TESTED | Enter | Type ordinary text and Enter outside the scanner field; no scan resolver or module action is triggered. | NOT TESTED | NOT TESTED | No hardware evidence |
| KEY-IN-SCAN-FIELD | NOT TESTED | USB or Bluetooth HID keyboard; model NOT TESTED | Enter | Manually typed identifier is indistinguishable from HID and follows the same untrusted scan validation path; no authentication or unintended transaction bypass. | NOT TESTED | NOT TESTED | No hardware evidence |
| MULTI-SEQUENTIAL | NOT TESTED | Two HID scanners, USB/Bluetooth; models NOT TESTED | Enter; record each | Use each scanner sequentially in one workflow; no stale/interleaved buffer or duplicate action. Source metadata is not evidence of device identity. | NOT TESTED | NOT TESTED | No hardware evidence |
| MULTI-CONCURRENT | NOT TESTED | Two HID scanners, USB/Bluetooth; models NOT TESTED | Enter; record each | Attempt concurrent input; interleaved frames must not yield an unintended accepted identity/action. If not demonstrably safe, record BLOCKED and prohibit simultaneous use. | NOT TESTED | NOT TESTED | No hardware evidence |
| GATE-USB-ARR | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter | Valid active card is backend-validated; only the existing authorized staff arrival action proceeds, with correct result/audit context. A scan alone is not authorization. | NOT TESTED | NOT TESTED | No hardware evidence |
| GATE-BT-ARR | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter | Same arrival checks as GATE-USB-ARR. | NOT TESTED | NOT TESTED | No hardware evidence |
| GATE-USB-DEP | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter | Active card is evaluated by the backend dismissal policy; only an allowed independent-dismissal decision plus explicit staff confirmation records departure. Pickup-required denial does not release the student. | NOT TESTED | NOT TESTED | No hardware evidence |
| GATE-BT-DEP | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter | Same policy, explicit-confirmation and pickup-separation checks as GATE-USB-DEP. | NOT TESTED | NOT TESTED | No hardware evidence |
| GATE-USB-PICKUP | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter | Pickup remains its separate existing workflow; a student ID scan alone is not pickup authorization. | NOT TESTED | NOT TESTED | No hardware evidence |
| GATE-BT-PICKUP | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter | Same pickup separation checks as GATE-USB-PICKUP. | NOT TESTED | NOT TESTED | No hardware evidence |
| GATE-USB-INVALID | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter | Malformed, invalid, revoked or unknown ID is rejected by existing backend validation; no successful movement. Legacy `GATE:<studentId>` is not reported as official card-token verification. | NOT TESTED | NOT TESTED | No hardware evidence |
| GATE-BT-INVALID | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter | Same malformed/invalid/revoked/unknown and legacy-reference checks as GATE-USB-INVALID. | NOT TESTED | NOT TESTED | No hardware evidence |
| GATE-USB-RAPID | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter | Duplicate/rapid emissions do not cause unintended repeated movement; a later legitimate rescan follows existing rules. | NOT TESTED | NOT TESTED | No hardware evidence |
| GATE-BT-RAPID | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter | Same duplicate/rapid checks as GATE-USB-RAPID. | NOT TESTED | NOT TESTED | No hardware evidence |
| GATE-USB-RECONNECT | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter | Unplug/reconnect during and between scans yields no false success; restore focus and safely retry. | NOT TESTED | NOT TESTED | No hardware evidence |
| GATE-BT-RECONNECT | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter | Disconnect/reconnect yields no false success; re-pair/reconnect at OS level as needed, restore focus and safely retry. | NOT TESTED | NOT TESTED | No hardware evidence |
| ATT-USB-ROSTER | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter | In-scope student is highlighted in selected roster; attendance is not automatically marked or saved. | NOT TESTED | NOT TESTED | No hardware evidence |
| ATT-BT-ROSTER | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter | Same roster-only behavior as ATT-USB-ROSTER. | NOT TESTED | NOT TESTED | No hardware evidence |
| ATT-USB-SCOPE | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter | Invalid, unknown or out-of-tenant/school/branch/section student does not highlight as a valid in-scope result. | NOT TESTED | NOT TESTED | No hardware evidence |
| ATT-BT-SCOPE | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter | Same scope checks as ATT-USB-SCOPE. | NOT TESTED | NOT TESTED | No hardware evidence |
| ATT-USB-RAPID | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter | Duplicate/rapid scans do not create or alter attendance marks; staff retains explicit mark/save control. | NOT TESTED | NOT TESTED | No hardware evidence |
| ATT-BT-RAPID | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter | Same duplicate/no-auto-mark checks as ATT-USB-RAPID. | NOT TESTED | NOT TESTED | No hardware evidence |
| EXAM-USB-IDENTITY | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter | Preview is limited to selected sitting/eligible candidate; invigilator explicitly confirms or rejects; separate one-time access code remains required; QR alone cannot authenticate; no Gate movement API call. | NOT TESTED | NOT TESTED | No hardware evidence |
| EXAM-BT-IDENTITY | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter | Same sitting, explicit decision, separate-code, no-QR-auth and no-Gate-call checks as EXAM-USB-IDENTITY. | NOT TESTED | NOT TESTED | No hardware evidence |
| LIB-USB-LOOKUP | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter | In-scope active student resolves and is selected as borrower; issue/return still requires the separate explicit action. | NOT TESTED | NOT TESTED | No hardware evidence |
| LIB-BT-LOOKUP | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter | Same lookup-only behavior as LIB-USB-LOOKUP. | NOT TESTED | NOT TESTED | No hardware evidence |
| LIB-USB-SCOPE | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter | Invalid/unknown and wrong-tenant/branch student is rejected; no borrower selection. | NOT TESTED | NOT TESTED | No hardware evidence |
| LIB-BT-SCOPE | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter | Same scope checks as LIB-USB-SCOPE. | NOT TESTED | NOT TESTED | No hardware evidence |
| LIB-USB-NO-TRANSACTION | NOT TESTED | USB HID 2D QR; model NOT TESTED | Enter | Repeated scan, scan while an operation is pending, or scan in a form field does not automatically issue or return a book. | NOT TESTED | NOT TESTED | No hardware evidence |
| LIB-BT-NO-TRANSACTION | NOT TESTED | Bluetooth HID 2D QR; model NOT TESTED | Enter | Same explicit-transaction checks as LIB-USB-NO-TRANSACTION. | NOT TESTED | NOT TESTED | No hardware evidence |
| CAM-GATE-COMPARE | NOT TESTED | Phone camera compared with USB and Bluetooth HID; exact models NOT TESTED | Record each scanner suffix | Scan the same active card through available Gate camera and each HID path; compare validated identity and Gate action separation. | NOT TESTED | NOT TESTED | No hardware evidence |
| CAM-ATT-COMPARE | NOT TESTED | Phone camera compared with USB and Bluetooth HID; exact models NOT TESTED | Record each scanner suffix | Where the mobile attendance camera path is available, compare same card's in-scope roster resolution; no mark/save from either input. | NOT TESTED | NOT TESTED | No hardware evidence |
| CAM-EXAM-COMPARE | NOT TESTED | Phone camera compared with USB and Bluetooth HID; exact models NOT TESTED | Record each scanner suffix | On mobile, compare same card's sitting-scoped preview; explicit decision and separate code remain required for either input. | NOT TESTED | NOT TESTED | No hardware evidence |
| CAM-LIB-COMPARE | NOT TESTED | Phone camera compared with USB and Bluetooth HID; exact models NOT TESTED | Record each scanner suffix | Compare same card's borrower resolution; neither input invokes issue/return automatically. | NOT TESTED | NOT TESTED | No hardware evidence |

## 5. Acceptance criteria and sign-off

Accept a host/scanner/configuration combination only when all applicable
matrix rows pass and the following hold:

- Student IDs and QR tokens remain identifiers only, never
  authentication credentials. Backend validation and authorization are
  authoritative; tenant and active-branch isolation is demonstrated.
- Examination identity remains sitting-scoped and requires explicit
  invigilator confirmation/rejection and the separate one-time
  candidate access code.
- Gate pickup remains separate from arrival/departure.
- Attendance scanning only resolves/highlights; it never marks or saves
  attendance by itself.
- Library scanning only resolves/selects a borrower; it never issues or
  returns a book by itself.
- Duplicate scans, partial frames, malformed/unknown identifiers,
  focus loss, disconnect and reconnect do not produce false successful
  scans or unintended repeated actions.
- Normal keyboard input outside the focused scanner field is
  unaffected. Text entered into the focused scanner field is treated as
  untrusted scan input and still must pass existing server validation.
- Evidence identifies exact host, scanner, firmware, suffix, app/browser
  build and test data context without exposing raw student tokens.

Record sign-off per tested combination (not once for a scanner family):
host/OS/browser-or-app version, scanner make/model/firmware,
connection/suffix/layout, matrix row IDs, failures and redacted evidence
location, operator, reviewer and date. Any new scanner firmware,
transport, host OS or app/browser input behavior requires a new
compatibility run.

**Current outcome: NOT TESTED.** Physical USB/Bluetooth 2D QR HID
scanners were not available during preparation. This document and
automated keyboard/coordinator tests are not physical acceptance
evidence.

## 6. Gate self-dismissal and unified student/pickup QR cases

These are additional functional acceptance cases for the Gate workflow.
They do not replace the physical-input matrix above. Automated API/UI
tests may verify workflow behavior, but physical scanner rows remain
**NOT TESTED** until exercised on the specified hardware.

| Test ID | Input / setup | Expected result | Actual result | Pass/fail | Evidence / notes |
|---|---|---|---|---|---|
| GATE-ID-ALLOW | Student is on campus; active opaque student-card QR; branch and student authorization, schedule, age and class all allow current local time. | Show full name, photo, class/grade, `STUDENT_CARD` type and `ALLOWED TO LEAVE`; require staff confirmation before departure is recorded. | NOT TESTED | NOT TESTED | Record redacted test context |
| GATE-ID-DENY | Branch pickup verification/self-dismissal requires authorization; student has no valid grant or a restriction applies. | Show correct student identity/photo and `NOT ALLOWED TO LEAVE` with reason; no departure movement. | NOT TESTED | NOT TESTED | Include branch policy and consent/approval state |
| GATE-STANDARD-DEPARTURE | Branch pickup verification and the student-level self-dismissal feature are both disabled; student has no explicit per-student authorization/restriction. | Valid active student card may use the standard branch departure path only after authenticated staff confirmation; no self-dismissal grant is created. Direct unconfirmed departure remains blocked. | NOT TESTED | NOT TESTED | Protects existing branch policy behavior |
| GATE-EXPLICIT-RESTRICTION | Same branch settings as GATE-STANDARD-DEPARTURE, but student has an explicit disable/revocation or active suspension. | Student-level restriction takes precedence; show denial and do not record departure. | NOT TESTED | NOT TESTED | Branch default cannot bypass explicit safety state |
| GATE-ID-LEGACY | Scan legacy `GATE:<studentId>` for an in-scope student. | Lookup may identify student, but reports `STUDENT_CARD_REQUIRED`; no confirmation or departure can be recorded. | NOT TESTED | NOT TESTED | Legacy QR is never authentication |
| GATE-ID-INVALID | Malformed, unknown, revoked/replaced, inactive or wrong-tenant/branch student token. | Reject without showing an unrelated profile or recording movement. | NOT TESTED | NOT TESTED | Verify no token in logs |
| GATE-ID-PHOTO | Scan valid in-scope student card when pickup verification is enabled and when disabled. | Correct student's photo, name and class/grade are displayed with scan type and decision in both cases. | NOT TESTED | NOT TESTED | Confirm private photo authorization |
| GATE-PICKUP-VALID | Scan valid existing `PICKUP:<code>:<secret>` QR for an active authorization. | Populate existing pickup credential workflow, validate via backend and show associated student photo and collector. Display `ALLOWED TO PICKUP`; QR scan alone does not release. | NOT TESTED | NOT TESTED | Explicit final release confirmation required |
| GATE-PICKUP-INVALID | Malformed, expired, revoked, redeemed or wrong-tenant pickup QR. | Show `NOT ALLOWED TO PICKUP`; do not expose another student's profile or record release. | NOT TESTED | NOT TESTED | Secret must not appear in UI errors, logs or audit |
| GATE-PICKUP-CONFIRM | Valid pickup QR and successful collector verification. | Preserve explicit staff release confirmation and existing pickup audit/release behavior. | NOT TESTED | NOT TESTED | Scan and release are distinct actions |
| GATE-DISMISSAL-DATES | Evaluate immediately before start date, at start, at end date and after end date. | Start date is inclusive; effective end date is inclusive; expired grant denies. | NOT TESTED | NOT TESTED | Use branch-local date |
| GATE-DISMISSAL-DAYS | Evaluate a configured permitted weekday and a prohibited weekday. | Allowed day can proceed if all other rules allow; prohibited day denies. | NOT TESTED | NOT TESTED | Weekday numbering Monday=1 through Sunday=7 |
| GATE-DISMISSAL-TIME | Evaluate before, at start, before end and at end of a configured same-day window. | Start is inclusive and end is exclusive; outside the window denies. | NOT TESTED | NOT TESTED | Include branch timezone and DST boundary |
| GATE-DISMISSAL-ELIGIBILITY | Student meets/fails configured age and class/grade eligibility. | Eligible student may proceed; ineligible student is denied server-side. | NOT TESTED | NOT TESTED | Test birthday and class changes at boundary |
| GATE-DISMISSAL-CONSENT | Parent-linked authorization is enabled/disabled; vary branch method configuration. | Parent enablement is recorded as consent without school co-approval; parent disable takes effect; no existing student gets an implicit grant. | NOT TESTED | NOT TESTED | Verify parent-child relationship and audit history |
| GATE-DISMISSAL-SCHOOL | Authorized staff grants/disables/revokes; test unauthorized staff and wrong resource scope. | Authorized decision is audited; unauthorized action is rejected; school restriction is not bypassed by client state. | NOT TESTED | NOT TESTED | SCHOOL_OWNER remains tenant-scoped |
| GATE-DISMISSAL-SUSPEND | Suspend an active grant, attempt departure, then reinstate. | Suspension denies while active; reinstatement restores eligibility only if all other policy conditions allow. | NOT TESTED | NOT TESTED | Verify actor, reason and timestamps |
| GATE-DISMISSAL-REVALIDATE | Preview allowed; alter/revoke policy or authorization before confirmation. | Confirmation reevaluates server state and denies stale preview; no movement is recorded. | NOT TESTED | NOT TESTED | Include simultaneous card revocation/change |
| GATE-DISMISSAL-CAMPUS | Student has authorization but is not currently on campus. | Departure is denied and no duplicate movement is created. | NOT TESTED | NOT TESTED | Arrival/departure transition regression |
| GATE-DISMISSAL-DUPLICATE | Repeat/rapidly submit identical departure confirmation. | At most one departure is recorded; subsequent request is rejected or safely reports existing state. | NOT TESTED | NOT TESTED | Verify database transaction behavior |
| GATE-QR-PARITY | Run same student-card and pickup QR cases through existing web and mobile camera/HID inputs. | Same server decision, identity/photo, wording and confirmation requirements; camera/HID are input adapters only. | NOT TESTED | NOT TESTED | Physical HID remains separately untested |

Use the required sign-off format in Section 5 for physical USB/Bluetooth
scanner runs. Automated test output is recorded separately and must not
be copied into the physical-result columns. Preserve the Gate arrival
workflow; verify that neither a student card nor a pickup QR alone acts
as authentication or a release confirmation.
