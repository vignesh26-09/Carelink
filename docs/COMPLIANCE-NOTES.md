# Privacy and compliance gaps

CareLink is currently a demonstration, with simulated billing and medicine delivery. The project makes no legal compliance certification.

| Principle | Current implementation and remaining work |
| --- | --- |
| Purpose limitation | Role-specific views exist. Stored clinical information needs a documented purpose and field-level access policy. |
| Consent | Versioned terms and privacy consent can be recorded through the patient API; mandatory onboarding consent and dependent consent remain pending. |
| Access control | Appointment ownership, hospital-specific doctor approval, scoped administrative reads and public DTO minimization exist. A complete authorization matrix and remaining tenant-scoped workflows are pending. |
| Data security | BCrypt, protected OTP digests and private certificate endpoints exist. Selected sensitive fields and MFA secrets use AES-GCM; rotating refresh tokens, rate limits and mandatory role MFA are implemented. Additional PHI encryption and recovery operations remain pending. |
| Audit and retention | Approval records and notification history exist. Authenticated API request attempts and outcomes are audited; scoped audit search, export and configurable retention are implemented. Domain-specific outcomes, background access and tamper-evident storage remain pending. |
| Individual rights | Editable profiles exist. Data export and deletion request tickets are persisted; verified fulfilment, deletion policy and dependent-consent workflows remain pending. |
| Operational governance | Backup verification, incident handling, provider contracts, risk review and appropriate deployment configuration require implementation and independent review. |

Use synthetic data during development and test runs. Any use with real healthcare records requires review by the responsible organization and qualified privacy, legal, security and clinical stakeholders.
