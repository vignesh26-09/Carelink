# Privacy and compliance gaps

CareLink is currently a demonstration, with simulated billing and medicine delivery. The project makes no legal compliance certification.

| Principle | Current implementation and remaining work |
| --- | --- |
| Purpose limitation | Role-specific views exist. Stored clinical information needs a documented purpose and field-level access policy. |
| Consent | Versioned terms and privacy consent are not yet stored. |
| Access control | Appointment ownership and hospital-specific doctor approval exist. Comprehensive tenant isolation and DTO minimization remain necessary. |
| Data security | BCrypt, protected OTP digests and private certificate endpoints exist. Column encryption, token rotation and enforceable MFA remain pending. |
| Audit and retention | Approval records and notification history exist. A dedicated clinical access audit log and retention lifecycle remain pending. |
| Individual rights | Editable profiles exist. Verified data export, deletion and dependent-consent workflows remain pending. |
| Operational governance | Backup verification, incident handling, provider contracts, risk review and appropriate deployment configuration require implementation and independent review. |

Use synthetic data during development and test runs. Any use with real healthcare records requires review by the responsible organization and qualified privacy, legal, security and clinical stakeholders.
