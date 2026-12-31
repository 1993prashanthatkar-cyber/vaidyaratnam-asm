# HiDoctor-aligned Vaidyaratnam ASM feature audit

Status: discovery baseline only. No existing app screens, Firestore collections, user records, or authentication configuration are deleted or migrated by this document.

## Scope constraint
Implement only capabilities supported by the publicly available HiDoctor / HD SFA descriptions and help material. Use Vaidyaratnam branding and original implementation; do not copy Swaas source code, assets, or proprietary UI artwork.

## Publicly confirmed HiDoctor capabilities
Sources reviewed on 2026-12-31:
- Google Play HiDoctor listing: https://play.google.com/store/apps/details?id=com.swaas.hidoctor
- Apple App Store HiDoctor SFA listing: https://apps.apple.com/in/app/hidoctor-sfa/id1219172659
- HD SFA listing: https://play.google.com/store/apps/details?id=com.swaas.hdsfa

Confirmed from the listings:
1. Field representatives and sales managers record daily activities.
2. Daily Call Report (DCR) entry works offline.
3. DCR can be saved/submitted locally and later uploaded to Head Office.
4. Calendar refresh retrieves current server data.
5. Managers can approve DCR and Tour Plan.
6. Managers can unlock DCR locks for their juniors.
7. HiDoctor includes eDetailing: centrally standardized digital content (PPT, PDF, HTML, video) can be downloaded to devices and played offline.

## Implementation mapping for this repository
- Retain the current Android/Kotlin/Jetpack Compose app and Firebase integration as the starting point.
- Retain existing user accounts and Firestore data; do not delete collections or change document schemas without a reviewed migration plan.
- Audit existing screens and data models against the confirmed capabilities above before changing navigation or removing any module.
- Prioritize DCR offline draft/save/upload lifecycle, calendar/server refresh, Tour Plan submission/approval, manager DCR approval/unlock, and offline eDetailing library.
- Keep existing GPS, POB, invoicing, stock, and sales modules untouched during this audit. They are not proven by the public HiDoctor listings reviewed here; decide whether they remain only after checking the user's strict feature-scope instruction against more complete HiDoctor documentation.

## Validation gates
1. Inventory current screens, navigation destinations, repositories, Firestore collections, and tests.
2. Mark each existing module as: confirmed HiDoctor capability, not yet verified, or outside confirmed scope.
3. Prepare a screen/data migration map before removing anything.
4. Implement on `feature/daily-gps-pob-invoice-approval` only.
5. Run targeted tests and full CI; do not call the APK complete until a successful build artifact is available.

## Important known open issue
The last known failing test is `DailyReportSubmissionTest.singleTapAfterFillingAllFields_triggersExactlyOneSaveAndOneRepositoryWrite`, failing at the saved `doctorCalls` assertion. Investigate from the current branch state and logs; do not make speculative edits.
