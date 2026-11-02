---
key: DATA_PROCESSING_AGREEMENT
title: Data Processing Agreement
category: AGREEMENT
scope: ORGANIZATION
requiresAcceptance: true
public: true
---
# Data Processing Agreement

**Effective date: {{effective_date}}**

This Data Processing Agreement ("DPA") is between the school that accepts it in {{service_name}} (the **"School"**, the **Controller**) and **{{company_name}}**{{company_registration_line}}, of {{company_address}} (the **"Provider"**, the **Processor**). It forms part of the Master Service Agreement and is entered into under the Nigeria Data Protection Act 2023 and applicable NDPC regulations (together, **"Data Protection Law"**).

## 1. Definitions
Terms such as *personal data*, *processing*, *controller*, *processor*, *data subject* and *personal data breach* have the meanings in Data Protection Law. **"School Personal Data"** means personal data that the School, its staff, parents or students enter into or generate through the Service, as described in Annex A.

## 2. Roles and instructions
2.1 The School is the controller of School Personal Data and the Provider is its processor.
2.2 The Provider will process School Personal Data **only on the School's documented instructions**, which are: this DPA, the Master Service Agreement, and the School's use and configuration of the Service. The Provider will tell the School if it believes an instruction breaches Data Protection Law.
2.3 The Provider will not use School Personal Data for its own purposes, for advertising, or for profiling, and will not sell it.
2.4 The School is responsible for the lawfulness of the data it enters, for having a lawful basis and any consent required (including parental or guardian consent for children), and for the accuracy of its instructions.

## 3. Confidentiality and personnel
The Provider will ensure that everyone who may access School Personal Data is bound by confidentiality, is trained on data protection, and has access only where their job requires it.

## 4. Security
The Provider will keep the technical and organisational measures in **Annex B**, which it may update as long as protection does not materially decrease.

## 5. Sub-processors
5.1 The School gives general authorisation for the sub-processors in **Annex C**.
5.2 The Provider will give at least **{{subprocessor_notice_days}} days' notice** (by email or in the Service) before adding or replacing a sub-processor. The School may object on reasonable data-protection grounds within that time; if the parties cannot resolve it, the School may end the affected part of the Service and receive a pro-rata refund of prepaid fees for it.
5.3 The Provider will bind each sub-processor to obligations that are no less protective than this DPA and remains responsible for their performance.

## 6. International transfers
The Provider will transfer School Personal Data outside Nigeria only where Data Protection Law allows it, for example to a country with adequate protection or with appropriate contractual safeguards, and will give the School information on request about the transfers made.

## 7. Helping the School with data subject requests
7.1 The Service lets the School access, correct, export and delete much of its data itself.
7.2 If a data subject contacts the Provider about School Personal Data, the Provider will not answer on its own account except to say that the request has been passed to the School, and will forward it to the School promptly.
7.3 The Provider will give reasonable help so the School can answer requests (access, correction, deletion, restriction, portability, objection) within the time the law allows. The School's instructions on a request will be carried out within **{{dsr_assistance_days}} days**.

## 8. Personal data breaches
8.1 The Provider will notify the School **without undue delay and within {{breach_notice_hours}} hours** after becoming aware of a personal data breach affecting School Personal Data.
8.2 The notice will, as far as then known, describe the nature of the breach, the data and people affected, likely consequences, and the measures taken or proposed, and will be updated as more is learned.
8.3 The School is responsible for deciding whether to notify the NDPC and data subjects, and the Provider will give the information and help it reasonably needs to do so within the time the law requires.

## 9. Assistance and records
The Provider will assist the School, taking into account the nature of processing, with data protection impact assessments and with consultation of the regulator, and will keep records of its processing activities for the School.

## 10. Audits
The Provider will give the School the information needed to show compliance and will allow audits, at the School's cost, no more than **once a year** (unless there has been a breach or a regulator requires it), on reasonable notice, during business hours, and subject to confidentiality and to protecting other customers' data.

## 11. Return and deletion
11.1 While the School's account is active, the School can export its data through the Service.
11.2 When the Master Service Agreement ends, the Provider will, at the School's choice, **return** School Personal Data in a common format and then **delete** it, within **{{data_return_days}} days**, except where law requires the Provider to keep a copy, in which case the Provider will protect it and process it only for that purpose.
11.3 Deleted data is removed from backups within **{{backup_purge_days}} days**.
11.4 On request the Provider will confirm deletion in writing.

## 12. Liability and term
This DPA lasts as long as the Provider processes School Personal Data. Liability under this DPA is subject to the limits in the Master Service Agreement, except where the law does not allow limitation.

## 13. Order of precedence and governing law
If this DPA conflicts with the Master Service Agreement on the processing of personal data, this DPA prevails. This DPA is governed by the law of **{{governing_law}}**.

---

## Annex A - Description of the processing
- **Subject matter and purpose:** providing the {{service_name}} school management platform to the School.
- **Duration:** the term of the Master Service Agreement and the return/deletion period in section 11.
- **Nature of processing:** hosting, storage, retrieval, display, transmission (including email, SMS and WhatsApp messages sent on the School's instruction), backup, and deletion.
- **Categories of data subjects:** students; parents and guardians; teachers and other staff; school administrators and other users.
- **Categories of personal data:**
  - Students: admission number, name, date of birth, gender, enrolment status and history, class and branch, parent links, attendance, assessment results, fee bills and payments, library records.
  - Parents and guardians: name, email, phone, relationship, payments made.
  - Staff and users: name, email, phone, role and permissions, sign-in time, audit-log entries.
  - School content: announcements, documents, images and logos, uploaded spreadsheets, support requests.
- **Special categories:** none intended. The School must not enter them unless it has a lawful basis and has told the Provider in writing.
- **Frequency:** continuous, for the duration of the Service.

## Annex B - Security measures
1. **Tenant isolation:** each School's data is logically separated, and every request is tied to the School of the signed-in user.
2. **Access control:** role-based permissions inside each School; platform-staff access limited by separate permissions and recorded.
3. **Authentication:** passwords stored only as one-way hashes; short-lived access tokens and refresh tokens; password-reset links that expire.
4. **Abuse protection:** rate limiting by address and device, request validation, and optional bot protection.
5. **Audit logging:** security-relevant and administrative actions are recorded.
6. **Files:** uploaded files are stored privately (never in a public folder), served only through authorised requests, checked for file type, size and, where enabled, scanned for malware.
7. **Data in transit and at rest:** {{encryption_statement}}
8. **Backups and recovery:** {{backup_statement}}
9. **Incident response:** documented procedure for detecting, containing and reporting incidents (section 8).
10. **Personnel:** confidentiality commitments and access on a need-to-know basis.
11. **Development:** database changes are versioned and reviewed; secrets are kept outside source code in production.

## Annex C - Sub-processors
| Sub-processor | Purpose | Location |
|---|---|---|
| Paystack | Card and bank payment processing for fees | {{paystack_location}} |
| Termii / Sendchamp / Twilio / Africa's Talking | SMS and WhatsApp delivery (as configured for the School's messages) | {{messaging_location}} |
| {{email_provider}} | Email delivery | {{email_location}} |
| Google reCAPTCHA (where enabled) | Bot protection on forms | United States |
| {{hosting_provider}} | Hosting, storage and backups | {{hosting_location}} |
