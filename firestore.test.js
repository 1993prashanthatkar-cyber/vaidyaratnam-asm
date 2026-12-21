const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "asm_prashant_uid";
const ADMIN_EMAIL = "1993prashanthatkar@gmail.com";
const MR1_UID = "mr_dayanand_uid";
const MR1_EMAIL = "dayanand@example.com";
const MR2_UID = "mr_suresh_uid";
const MR2_EMAIL = "suresh@example.com";
const INTRUDER_UID = "intruder_uid";
const INTRUDER_EMAIL = "intruder@example.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
}

function mr1Context() {
  return testEnv.authenticatedContext(MR1_UID, {
    email: MR1_EMAIL,
    email_verified: true,
  });
}

function mr2Context() {
  return testEnv.authenticatedContext(MR2_UID, {
    email: MR2_EMAIL,
    email_verified: true,
  });
}

function intruderContext() {
  return testEnv.authenticatedContext(INTRUDER_UID, {
    email: INTRUDER_EMAIL,
    email_verified: true,
  });
}

async function seedUserProfilesAndBindings() {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      name: "Prashant Hatkar",
      email: ADMIN_EMAIL,
      role: "ASM",
      mrId: "asm_prashant",
      territory: "Maharashtra Division",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(MR1_UID).set({
      userId: MR1_UID,
      name: "Dayanand Hatkar",
      email: MR1_EMAIL,
      role: "MR",
      mrId: "mr_dayanand",
      territory: "Pune West & Pimpri-Chinchwad",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(MR2_UID).set({
      userId: MR2_UID,
      name: "Suresh Ghorpade",
      email: MR2_EMAIL,
      role: "MR",
      mrId: "mr_suresh",
      territory: "Pune East & Baramati",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("mr_accounts").doc("mr_dayanand").set({
      mrId: "mr_dayanand",
      mrName: "Dayanand Hatkar",
      territory: "Pune West & Pimpri-Chinchwad",
      assignedEmail: MR1_EMAIL,
      claimedUid: MR1_UID,
      defaultMonthlyTarget: 300000,
      defaultPobTarget: 150000,
      updatedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("mr_accounts").doc("mr_suresh").set({
      mrId: "mr_suresh",
      mrName: "Suresh Ghorpade",
      territory: "Pune East & Baramati",
      assignedEmail: MR2_EMAIL,
      claimedUid: MR2_UID,
      defaultMonthlyTarget: 380000,
      defaultPobTarget: 150000,
      updatedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    });
  });
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("daily_reports").get());
  await assertFails(unauthDb.collection("doctors").get());
  await assertFails(unauthDb.collection("mr_accounts").doc("mr_dayanand").get());
  await assertFails(
    unauthDb.collection("daily_reports").doc("rep_1").set({
      ownerUid: MR1_UID,
      mrId: "mr_dayanand",
      mrName: "Dayanand Hatkar",
      reportDate: "2026-12-13",
      monthKey: "2026-12",
      route: "Pune West",
      doctorCalls: 8,
      retailCalls: 5,
      pobAmount: 4800,
      secondarySales: 12500,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User profiles & MR account bindings enforce strict 1-to-1 accounts and prevent escalation", async () => {
  const mr1Db = mr1Context().firestore();
  const mr2Db = mr2Context().firestore();
  const intruderDb = intruderContext().firestore();
  const adminDb = adminContext().firestore();
  const now = new Date(Date.now() - 2000);

  // Verified bootstrapped ASM admin succeeds and configures MR1 email + ₹3,00,000 default target
  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      name: "Prashant Hatkar",
      email: ADMIN_EMAIL,
      role: "ASM",
      mrId: "asm_prashant",
      territory: "Maharashtra Division",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("mr_accounts").doc("mr_dayanand").set({
      mrId: "mr_dayanand",
      mrName: "Dayanand Hatkar",
      territory: "Pune West & Pimpri-Chinchwad",
      assignedEmail: MR1_EMAIL,
      claimedUid: "",
      defaultMonthlyTarget: 300000,
      defaultPobTarget: 150000,
      updatedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // MR cannot self-assign ASM role
  await assertFails(
    mr1Db.collection("users").doc(MR1_UID).set({
      userId: MR1_UID,
      name: "Dayanand Hatkar",
      email: MR1_EMAIL,
      role: "ASM",
      mrId: "mr_dayanand",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Intruder cannot create profile for mr_dayanand when assigned to dayanand@example.com
  await assertFails(
    intruderDb.collection("users").doc(INTRUDER_UID).set({
      userId: INTRUDER_UID,
      name: "Dayanand Hatkar",
      email: INTRUDER_EMAIL,
      role: "MR",
      mrId: "mr_dayanand",
      territory: "Pune West",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Authorized MR1 succeeds creating profile and claiming mr_dayanand slot
  await assertSucceeds(
    mr1Db.collection("users").doc(MR1_UID).set({
      userId: MR1_UID,
      name: "Dayanand Hatkar",
      email: MR1_EMAIL,
      role: "MR",
      mrId: "mr_dayanand",
      territory: "Pune West & Pimpri-Chinchwad",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    mr1Db.collection("mr_accounts").doc("mr_dayanand").update({
      assignedEmail: MR1_EMAIL,
      claimedUid: MR1_UID,
      updatedByUid: MR1_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // MR1 cannot switch mrId to mr_suresh or escalate role to ASM
  await assertFails(
    mr1Db.collection("users").doc(MR1_UID).update({
      mrId: "mr_suresh",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    mr1Db.collection("users").doc(MR1_UID).update({
      role: "ASM",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Same Google user MR1 cannot also claim mr_suresh slot
  await assertFails(
    mr1Db.collection("mr_accounts").doc("mr_suresh").set({
      mrId: "mr_suresh",
      mrName: "Suresh Ghorpade",
      territory: "Pune East & Baramati",
      assignedEmail: MR1_EMAIL,
      claimedUid: MR1_UID,
      defaultMonthlyTarget: 380000,
      defaultPobTarget: 150000,
      updatedByUid: MR1_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // MR2 can claim unclaimed mr_suresh slot with ₹3,80,000 default target
  await assertSucceeds(
    mr2Db.collection("users").doc(MR2_UID).set({
      userId: MR2_UID,
      name: "Suresh Ghorpade",
      email: MR2_EMAIL,
      role: "MR",
      mrId: "mr_suresh",
      territory: "Pune East & Baramati",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    mr2Db.collection("mr_accounts").doc("mr_suresh").set({
      mrId: "mr_suresh",
      mrName: "Suresh Ghorpade",
      territory: "Pune East & Baramati",
      assignedEmail: MR2_EMAIL,
      claimedUid: MR2_UID,
      defaultMonthlyTarget: 380000,
      defaultPobTarget: 150000,
      updatedByUid: MR2_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Spoofed unverified admin email cannot create ASM profile
  const spoofDb = spoofedAdminContext().firestore();
  await assertFails(
    spoofDb.collection("users").doc("spoof_uid").set({
      userId: "spoof_uid",
      name: "Spoof",
      email: ADMIN_EMAIL,
      role: "ASM",
      mrId: "asm_prashant",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Daily Reports: MR isolation, mrId spoofing denial, and ASM Admin full access", async () => {
  await seedUserProfilesAndBindings();
  const mr1Db = mr1Context().firestore();
  const mr2Db = mr2Context().firestore();
  const adminDb = adminContext().firestore();
  const created = new Date(Date.now() - 5000);

  // MR1 creates daily report for mr_dayanand
  await assertSucceeds(
    mr1Db.collection("daily_reports").doc("rep_1").set({
      ownerUid: MR1_UID,
      mrId: "mr_dayanand",
      mrName: "Dayanand Hatkar",
      reportDate: "2026-12-13",
      monthKey: "2026-12",
      route: "Kothrud - Karve Nagar",
      doctorCalls: 10,
      retailCalls: 6,
      pobAmount: 6400.0,
      secondarySales: 14200.0,
      remarks: "Strong response for Dhanwantharam Thailam",
      createdAt: created,
      updatedAt: created,
    })
  );

  // MR1 CANNOT create a daily report stamped as MR2 (mr_suresh)
  await assertFails(
    mr1Db.collection("daily_reports").doc("rep_spoof_mr").set({
      ownerUid: MR1_UID,
      mrId: "mr_suresh",
      mrName: "Suresh Ghorpade",
      reportDate: "2026-12-13",
      monthKey: "2026-12",
      route: "Hadapsar",
      doctorCalls: 4,
      retailCalls: 2,
      pobAmount: 1000.0,
      secondarySales: 3000.0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // MR1 edits own report (cannot reassign mrId to mr_suresh)
  await assertSucceeds(
    mr1Db.collection("daily_reports").doc("rep_1").update({
      doctorCalls: 12,
      secondarySales: 15800.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    mr1Db.collection("daily_reports").doc("rep_1").update({
      mrId: "mr_suresh",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // MR2 cannot read, query MR1's mrId, list unfiltered, update, or delete MR1's report
  await assertFails(mr2Db.collection("daily_reports").doc("rep_1").get());
  await assertFails(mr2Db.collection("daily_reports").get());
  await assertFails(
    mr2Db.collection("daily_reports").where("mrId", "==", "mr_dayanand").get()
  );
  await assertFails(
    mr2Db.collection("daily_reports").doc("rep_1").update({
      route: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(mr2Db.collection("daily_reports").doc("rep_1").delete());

  // MR1 filtered query by mrId succeeds
  await assertSucceeds(
    mr1Db.collection("daily_reports").where("mrId", "==", "mr_dayanand").get()
  );

  // ASM Admin can read combined and MR-filtered queries, and create/edit/delete for either MR
  await assertSucceeds(adminDb.collection("daily_reports").get());
  await assertSucceeds(
    adminDb.collection("daily_reports").where("mrId", "==", "mr_dayanand").get()
  );
  await assertSucceeds(
    adminDb.collection("daily_reports").doc("rep_admin_for_mr2").set({
      ownerUid: ADMIN_UID,
      mrId: "mr_suresh",
      mrName: "Suresh Ghorpade",
      reportDate: "2026-12-13",
      monthKey: "2026-12",
      route: "Hadapsar - Baramati",
      doctorCalls: 8,
      retailCalls: 5,
      pobAmount: 4000.0,
      secondarySales: 22000.0,
      createdAt: created,
      updatedAt: created,
    })
  );
  // MR2 can see and update report assigned to mr_suresh, while MR1 cannot
  await assertSucceeds(
    mr2Db.collection("daily_reports").where("mrId", "==", "mr_suresh").get()
  );
  await assertFails(
    mr1Db.collection("daily_reports").doc("rep_admin_for_mr2").get()
  );
});

test("Doctor CRM & Visits: enforces parent doctor ownership and cross-MR isolation", async () => {
  await seedUserProfilesAndBindings();
  const mr1Db = mr1Context().firestore();
  const mr2Db = mr2Context().firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    mr1Db.collection("doctors").doc("doc_1").set({
      ownerUid: MR1_UID,
      mrId: "mr_dayanand",
      mrName: "Dayanand Hatkar",
      doctorName: "Dr. Deshmukh",
      location: "Kothrud, Pune",
      specialty: "Kayachikitsa",
      phone: "9876543210",
      totalVisits: 0,
      lastVisitDate: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Orphan visit (doctorId missing) must fail
  await assertFails(
    mr1Db.collection("doctor_visits").doc("vis_orphan").set({
      ownerUid: MR1_UID,
      mrId: "mr_dayanand",
      mrName: "Dayanand Hatkar",
      doctorId: "non_existent_doc",
      doctorName: "Dr. Ghost",
      visitDate: "2026-12-13",
      remarks: "Sample visit",
      createdAt: created,
      updatedAt: created,
    })
  );

  // MR2 cannot log a visit against MR1's doctor
  await assertFails(
    mr2Db.collection("doctor_visits").doc("vis_cross_mr").set({
      ownerUid: MR2_UID,
      mrId: "mr_suresh",
      mrName: "Suresh Ghorpade",
      doctorId: "doc_1",
      doctorName: "Dr. Deshmukh",
      visitDate: "2026-12-13",
      remarks: "Cross-MR hijack",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid visit referencing doc_1 succeeds
  await assertSucceeds(
    mr1Db.collection("doctor_visits").doc("vis_1").set({
      ownerUid: MR1_UID,
      mrId: "mr_dayanand",
      mrName: "Dayanand Hatkar",
      doctorId: "doc_1",
      doctorName: "Dr. Deshmukh",
      visitDate: "2026-12-13",
      remarks: "Detailed Sahacharadi Kashayam",
      productsDetailed: "Sahacharadi Kashayam, Dhanwantharam Thailam",
      createdAt: created,
      updatedAt: created,
    })
  );

  // MR2 cannot read or query MR1's doctor or visit
  await assertFails(mr2Db.collection("doctors").doc("doc_1").get());
  await assertFails(mr2Db.collection("doctor_visits").doc("vis_1").get());
  await assertFails(
    mr2Db.collection("doctor_visits").where("mrId", "==", "mr_dayanand").get()
  );
  await assertSucceeds(
    mr1Db.collection("doctor_visits").where("mrId", "==", "mr_dayanand").get()
  );
});

test("POB Orders & Monthly Targets: per-MR isolation + ASM-only target writes (3L / 3.8L)", async () => {
  await seedUserProfilesAndBindings();
  const mr1Db = mr1Context().firestore();
  const mr2Db = mr2Context().firestore();
  const adminDb = adminContext().firestore();
  const created = new Date(Date.now() - 4000);

  await assertSucceeds(
    mr1Db.collection("pob_orders").doc("pob_1").set({
      ownerUid: MR1_UID,
      mrId: "mr_dayanand",
      mrName: "Dayanand Hatkar",
      orderDate: "2026-12-13",
      monthKey: "2026-12",
      partyName: "Ayurveda Medicals, Pune",
      items: [
        {
          productName: "Dhanwantharam Thailam (200ml)",
          quantity: 10,
          mrp: 240.0,
          grossAmount: 2400.0,
          discountAmount: 480.0,
          netAmount: 1920.0,
        },
      ],
      totalGrossAmount: 2400.0,
      discountPercent: 20.0,
      totalDiscountAmount: 480.0,
      totalNetAmount: 1920.0,
      remarks: "Monthly stock order",
      createdAt: created,
      updatedAt: created,
    })
  );

  // MR2 cannot read/edit/delete MR1's POB order
  await assertFails(mr2Db.collection("pob_orders").doc("pob_1").get());
  await assertFails(
    mr2Db.collection("pob_orders").where("mrId", "==", "mr_dayanand").get()
  );
  await assertFails(mr2Db.collection("pob_orders").doc("pob_1").delete());

  // Empty items array must fail
  await assertFails(
    mr1Db.collection("pob_orders").doc("pob_empty").set({
      ownerUid: MR1_UID,
      mrId: "mr_dayanand",
      mrName: "Dayanand Hatkar",
      orderDate: "2026-12-13",
      monthKey: "2026-12",
      partyName: "Ayurveda Medicals",
      items: [],
      totalGrossAmount: 0,
      discountPercent: 20.0,
      totalDiscountAmount: 0,
      totalNetAmount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // MRs CANNOT create or update monthly_targets (ASM Admin only!)
  await assertFails(
    mr1Db.collection("monthly_targets").doc("mr_dayanand_2026-12").set({
      ownerUid: MR1_UID,
      mrId: "mr_dayanand",
      mrName: "Dayanand Hatkar",
      monthKey: "2026-12",
      secondarySalesTarget: 100.0,
      pobTarget: 100.0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // ASM Admin creates monthly targets: ₹3,00,000 for Dayanand & ₹3,80,000 for Suresh
  await assertSucceeds(
    adminDb.collection("monthly_targets").doc("mr_dayanand_2026-12").set({
      ownerUid: ADMIN_UID,
      mrId: "mr_dayanand",
      mrName: "Dayanand Hatkar",
      monthKey: "2026-12",
      secondarySalesTarget: 300000.0,
      pobTarget: 150000.0,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    adminDb.collection("monthly_targets").doc("mr_suresh_2026-12").set({
      ownerUid: ADMIN_UID,
      mrId: "mr_suresh",
      mrName: "Suresh Ghorpade",
      monthKey: "2026-12",
      secondarySalesTarget: 380000.0,
      pobTarget: 150000.0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Each MR can read ONLY their own monthly target, not the other MR's
  await assertSucceeds(
    mr1Db.collection("monthly_targets").where("mrId", "==", "mr_dayanand").get()
  );
  await assertFails(
    mr1Db.collection("monthly_targets").doc("mr_suresh_2026-12").get()
  );
  await assertSucceeds(
    mr2Db.collection("monthly_targets").where("mrId", "==", "mr_suresh").get()
  );
  await assertFails(
    mr2Db.collection("monthly_targets").doc("mr_dayanand_2026-12").get()
  );
});

test("Users Role collection: ASM Admin lists & audits all roles while MRs can only read own profile", async () => {
  await seedUserProfilesAndBindings();
  const adminDb = adminContext().firestore();
  const mr1Db = mr1Context().firestore();
  const mr2Db = mr2Context().firestore();

  // ASM Admin can list and read all user role documents and update an MR profile without overwriting createdAt
  const allUsersSnap = await assertSucceeds(adminDb.collection("users").get());
  if (allUsersSnap.size !== 3) {
    throw new Error(`Expected 3 user profiles, found ${allUsersSnap.size}`);
  }
  await assertSucceeds(adminDb.collection("users").doc(MR1_UID).get());
  await assertSucceeds(adminDb.collection("users").doc(MR2_UID).get());
  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).update({
      email: ADMIN_EMAIL,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Each MR can read/query ONLY their own user profile doc
  await assertSucceeds(mr1Db.collection("users").doc(MR1_UID).get());
  await assertSucceeds(mr1Db.collection("users").where("userId", "==", MR1_UID).get());
  await assertFails(mr1Db.collection("users").get());
  await assertFails(mr1Db.collection("users").doc(MR2_UID).get());
  await assertFails(mr1Db.collection("users").doc(ADMIN_UID).get());

  await assertSucceeds(mr2Db.collection("users").doc(MR2_UID).get());
  await assertSucceeds(mr2Db.collection("users").where("userId", "==", MR2_UID).get());
  await assertFails(mr2Db.collection("users").get());
  await assertFails(mr2Db.collection("users").doc(MR1_UID).get());
  await assertFails(mr2Db.collection("users").doc(ADMIN_UID).get());
});

test("Smart Image Scanner collections: enforce strict MR isolation and ASM Admin cross-MR access", async () => {
  await seedUserProfilesAndBindings();
  const mr1Db = mr1Context().firestore();
  const mr2Db = mr2Context().firestore();
  const adminDb = adminContext().firestore();
  const created = new Date(Date.now() - 3000);
  const hashA = "a".repeat(64);
  const hashB = "b".repeat(64);
  const hashC = "c".repeat(64);

  // 1. Scanned Price Lists
  await assertSucceeds(
    mr1Db.collection("scanned_price_lists").doc("pl_1").set({
      ownerUid: MR1_UID,
      mrId: "mr_dayanand",
      mrName: "Dayanand Hatkar",
      uploadedByName: "Dayanand Hatkar",
      uploadedByEmail: MR1_EMAIL,
      uploadDate: "2026-12-16",
      effectiveDate: "2026-12-16",
      monthKey: "2026-12",
      title: "Vaidyaratnam Price List Dec 2026",
      sourceFileName: "pricelist.pdf",
      sourceMimeType: "application/pdf",
      documentHash: hashA,
      isLatest: true,
      items: [{ productCode: "VR-01", productName: "Dhanwantharam Thailam", mrp: 245.0, ptr: 196.0 }],
      totalItems: 1,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(mr2Db.collection("scanned_price_lists").doc("pl_1").get());
  await assertFails(mr2Db.collection("scanned_price_lists").where("mrId", "==", "mr_dayanand").get());
  await assertSucceeds(mr1Db.collection("scanned_price_lists").where("mrId", "==", "mr_dayanand").get());
  await assertSucceeds(adminDb.collection("scanned_price_lists").get());

  // 2. Scanned Stock Statements
  await assertSucceeds(
    mr1Db.collection("scanned_stock_statements").doc("ss_1").set({
      ownerUid: MR1_UID,
      mrId: "mr_dayanand",
      mrName: "Dayanand Hatkar",
      uploadedByName: "Dayanand Hatkar",
      uploadedByEmail: MR1_EMAIL,
      uploadDate: "2026-12-16",
      statementDate: "2026-12-15",
      monthKey: "2026-12",
      stockistName: "Pune Ayurveda Distributors",
      sourceFileName: "stock_dec15.jpg",
      sourceMimeType: "image/jpeg",
      documentHash: hashB,
      items: [{ productCode: "VR-01", productName: "Dhanwantharam Thailam", availableStock: 40, stockValue: 7680.0 }],
      totalQuantity: 40,
      totalStockValue: 7680.0,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(mr2Db.collection("scanned_stock_statements").doc("ss_1").get());
  await assertFails(mr2Db.collection("scanned_stock_statements").doc("ss_1").delete());
  await assertSucceeds(adminDb.collection("scanned_stock_statements").doc("ss_1").get());

  // 3. Scanned Order Documents + linked POB atomic write
  const batch = mr1Db.batch();
  batch.set(mr1Db.collection("pob_orders").doc("pob_scan_1"), {
    ownerUid: MR1_UID,
    mrId: "mr_dayanand",
    mrName: "Dayanand Hatkar",
    orderDate: "2026-12-16",
    monthKey: "2026-12",
    partyName: "Ayurveda Pharmacy",
    items: [{ productName: "Dhanwantharam Thailam (200ml)", quantity: 10, mrp: 240.0, grossAmount: 2400.0, discountAmount: 480.0, netAmount: 1920.0 }],
    totalGrossAmount: 2400.0,
    discountPercent: 20.0,
    totalDiscountAmount: 480.0,
    totalNetAmount: 1920.0,
    remarks: "Scanned Order (order.png)",
    createdAt: created,
    updatedAt: created,
  });
  batch.set(mr1Db.collection("scanned_order_documents").doc("so_1"), {
    ownerUid: MR1_UID,
    mrId: "mr_dayanand",
    mrName: "Dayanand Hatkar",
    uploadedByName: "Dayanand Hatkar",
    uploadedByEmail: MR1_EMAIL,
    uploadDate: "2026-12-16",
    orderDate: "2026-12-16",
    monthKey: "2026-12",
    partyName: "Ayurveda Pharmacy",
    sourceFileName: "order.png",
    sourceMimeType: "image/png",
    documentHash: hashC,
    items: [{ productCode: "VR-01", productName: "Dhanwantharam Thailam (200ml)", quantity: 10, mrp: 240.0, ptr: 192.0, grossAmount: 2400.0, discountAmount: 480.0, netAmount: 1920.0 }],
    totalGrossAmount: 2400.0,
    totalDiscountAmount: 480.0,
    totalNetAmount: 1920.0,
    linkedPobOrderId: "pob_scan_1",
    createdAt: created,
    updatedAt: created,
  });
  await assertSucceeds(batch.commit());

  await assertFails(mr2Db.collection("scanned_order_documents").doc("so_1").get());
  await assertFails(
    mr1Db.collection("scanned_order_documents").doc("so_spoof").set({
      ownerUid: MR1_UID,
      mrId: "mr_suresh",
      mrName: "Suresh Ghorpade",
      uploadedByName: "Dayanand Hatkar",
      uploadedByEmail: MR1_EMAIL,
      uploadDate: "2026-12-16",
      orderDate: "2026-12-16",
      monthKey: "2026-12",
      partyName: "Spoof Pharmacy",
      sourceFileName: "spoof.jpg",
      sourceMimeType: "image/jpeg",
      documentHash: hashC,
      items: [{ productCode: "VR-01", productName: "Dhanwantharam", quantity: 1, mrp: 240.0 }],
      totalGrossAmount: 240.0,
      totalDiscountAmount: 48.0,
      totalNetAmount: 192.0,
      linkedPobOrderId: "pob_spoof",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(adminDb.collection("scanned_order_documents").get());
});

test("Inventory Main Stock & Ledger: ASM Admin manages opening stock, MRs can read only and cannot edit directly", async () => {
  await seedUserProfilesAndBindings();
  const adminDb = adminContext().firestore();
  const mr1Db = mr1Context().firestore();
  const now = new Date(Date.now() - 3000);

  // ASM Admin creates Opening Stock item + OPENING_STOCK ledger entry atomically
  const batch = adminDb.batch();
  batch.set(adminDb.collection("main_stock").doc("VR-01"), {
    productCode: "VR-01",
    productName: "Dhanwantharam Thailam (200ml)",
    category: "Thailam",
    packSize: "200ml",
    openingStock: 100,
    totalPurchasedQty: 0,
    totalPobDeductedQty: 0,
    totalAdjustedQty: 0,
    availableStock: 100,
    lowStockThreshold: 20,
    unitMrp: 240.0,
    unitPtr: 192.0,
    lastTransactionId: "open_VR-01",
    lastTransactionType: "OPENING_STOCK",
    lastReferenceId: "OPENING",
    updatedByUid: ADMIN_UID,
    updatedByName: "Prashant Hatkar",
    createdAt: now,
    updatedAt: now,
  });
  batch.set(adminDb.collection("stock_ledger").doc("open_VR-01"), {
    productCode: "VR-01",
    productName: "Dhanwantharam Thailam (200ml)",
    transactionType: "OPENING_STOCK",
    referenceId: "OPENING",
    referenceType: "OPENING_STOCK",
    mrId: "",
    mrName: "",
    partyOrSupplierName: "Main Depot",
    openingBalance: 0,
    quantityChange: 100,
    closingBalance: 100,
    freeQtyIncluded: 0,
    performedByUid: ADMIN_UID,
    performedByName: "Prashant Hatkar",
    transactionDate: "2026-12-17",
    monthKey: "2026-12",
    remarks: "Initial Main Stock",
    createdAt: now,
  });
  await assertSucceeds(batch.commit());

  // MRs can read main_stock
  await assertSucceeds(mr1Db.collection("main_stock").get());
  await assertSucceeds(mr1Db.collection("main_stock").doc("VR-01").get());

  // MR CANNOT create, delete, or arbitrarily edit main_stock
  await assertFails(
    mr1Db.collection("main_stock").doc("VR-02").set({
      productCode: "VR-02",
      productName: "Sahacharadi Kashayam",
      openingStock: 50,
      totalPurchasedQty: 0,
      totalPobDeductedQty: 0,
      totalAdjustedQty: 0,
      availableStock: 50,
      lowStockThreshold: 10,
      unitMrp: 185.0,
      unitPtr: 148.0,
      lastTransactionType: "OPENING_STOCK",
      updatedByUid: MR1_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    mr1Db.collection("main_stock").doc("VR-01").update({
      availableStock: 999,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(mr1Db.collection("main_stock").doc("VR-01").delete());

  // Stock ledger is strictly immutable (update/delete fail even for Admin)
  await assertFails(
    adminDb.collection("stock_ledger").doc("open_VR-01").update({ quantityChange: 500 })
  );
  await assertFails(adminDb.collection("stock_ledger").doc("open_VR-01").delete());
});

test("POB Stock Deduction & Cancellation Reversal: atomic transaction security and tamper resistance", async () => {
  await seedUserProfilesAndBindings();
  const adminDb = adminContext().firestore();
  const mr1Db = mr1Context().firestore();
  const mr2Db = mr2Context().firestore();
  const t0 = new Date(Date.now() - 5000);

  await assertSucceeds(
    adminDb.collection("main_stock").doc("VR-01").set({
      productCode: "VR-01",
      productName: "Dhanwantharam Thailam (200ml)",
      openingStock: 100,
      totalPurchasedQty: 0,
      totalPobDeductedQty: 0,
      totalAdjustedQty: 0,
      availableStock: 100,
      lowStockThreshold: 20,
      unitMrp: 240.0,
      unitPtr: 192.0,
      lastTransactionId: "open_VR-01",
      lastTransactionType: "OPENING_STOCK",
      lastReferenceId: "OPENING",
      updatedByUid: ADMIN_UID,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // MR1 confirms POB for 12 units of VR-01 in a single atomic batch/transaction
  const t1 = new Date(Date.now() - 3000);
  const confirmBatch = mr1Db.batch();
  confirmBatch.set(mr1Db.collection("pob_orders").doc("pob_inv_1"), {
    ownerUid: MR1_UID,
    mrId: "mr_dayanand",
    mrName: "Dayanand Hatkar",
    orderDate: "2026-12-17",
    monthKey: "2026-12",
    partyName: "Ayurveda Medicals",
    items: [
      {
        productCode: "VR-01",
        productName: "Dhanwantharam Thailam (200ml)",
        quantity: 12,
        mrp: 240.0,
        grossAmount: 2880.0,
        discountAmount: 576.0,
        netAmount: 2304.0,
        openingStockSnapshot: 100,
        remainingStockSnapshot: 88,
      },
    ],
    totalGrossAmount: 2880.0,
    discountPercent: 20.0,
    totalDiscountAmount: 576.0,
    totalNetAmount: 2304.0,
    status: "CONFIRMED",
    stockDeducted: true,
    stockReversed: false,
    confirmedAt: t1,
    createdAt: t1,
    updatedAt: t1,
  });
  confirmBatch.update(mr1Db.collection("main_stock").doc("VR-01"), {
    availableStock: 88,
    totalPobDeductedQty: 12,
    lastTransactionId: "pob_ded_pob_inv_1_VR-01",
    lastTransactionType: "POB_DEDUCTION",
    lastReferenceId: "pob_inv_1",
    updatedByUid: MR1_UID,
    updatedByName: "Dayanand Hatkar",
    updatedAt: t1,
  });
  confirmBatch.set(mr1Db.collection("stock_ledger").doc("pob_ded_pob_inv_1_VR-01"), {
    productCode: "VR-01",
    productName: "Dhanwantharam Thailam (200ml)",
    transactionType: "POB_DEDUCTION",
    referenceId: "pob_inv_1",
    referenceType: "POB_ORDER",
    mrId: "mr_dayanand",
    mrName: "Dayanand Hatkar",
    partyOrSupplierName: "Ayurveda Medicals",
    openingBalance: 100,
    quantityChange: -12,
    closingBalance: 88,
    freeQtyIncluded: 0,
    performedByUid: MR1_UID,
    performedByName: "Dayanand Hatkar",
    transactionDate: "2026-12-17",
    monthKey: "2026-12",
    remarks: "POB Confirmed",
    createdAt: t1,
  });
  await assertSucceeds(confirmBatch.commit());

  // MR1 cannot manipulate totalPobDeductedQty without matching availableStock conservation
  const tBad = new Date(Date.now() - 2500);
  const badBatch = mr1Db.batch();
  badBatch.set(mr1Db.collection("pob_orders").doc("pob_bad"), {
    ownerUid: MR1_UID,
    mrId: "mr_dayanand",
    mrName: "Dayanand Hatkar",
    orderDate: "2026-12-17",
    monthKey: "2026-12",
    partyName: "Bad Pharmacy",
    items: [{ productCode: "VR-01", productName: "Dhanwantharam Thailam (200ml)", quantity: 5, mrp: 240.0, grossAmount: 1200.0, discountAmount: 240.0, netAmount: 960.0 }],
    totalGrossAmount: 1200.0,
    discountPercent: 20.0,
    totalDiscountAmount: 240.0,
    totalNetAmount: 960.0,
    status: "CONFIRMED",
    stockDeducted: true,
    stockReversed: false,
    createdAt: tBad,
    updatedAt: tBad,
  });
  badBatch.update(mr1Db.collection("main_stock").doc("VR-01"), {
    availableStock: 99,
    totalPobDeductedQty: 12,
    lastTransactionId: "pob_ded_pob_bad_VR-01",
    lastTransactionType: "POB_DEDUCTION",
    lastReferenceId: "pob_bad",
    updatedByUid: MR1_UID,
    updatedAt: tBad,
  });
  badBatch.set(mr1Db.collection("stock_ledger").doc("pob_ded_pob_bad_VR-01"), {
    productCode: "VR-01",
    productName: "Dhanwantharam Thailam (200ml)",
    transactionType: "POB_DEDUCTION",
    referenceId: "pob_bad",
    referenceType: "POB_ORDER",
    mrId: "mr_dayanand",
    mrName: "Dayanand Hatkar",
    openingBalance: 88,
    quantityChange: 11,
    closingBalance: 99,
    freeQtyIncluded: 0,
    performedByUid: MR1_UID,
    performedByName: "Dayanand Hatkar",
    transactionDate: "2026-12-17",
    monthKey: "2026-12",
    createdAt: tBad,
  });
  await assertFails(badBatch.commit());

  // MR1 can query only own stock_ledger entries; MR2 cannot query MR1's ledger or unfiltered ledger
  await assertSucceeds(mr1Db.collection("stock_ledger").where("mrId", "==", "mr_dayanand").get());
  await assertFails(mr1Db.collection("stock_ledger").get());
  await assertFails(mr2Db.collection("stock_ledger").where("mrId", "==", "mr_dayanand").get());
  await assertSucceeds(adminDb.collection("stock_ledger").get());

  // MR1 cancels pob_inv_1 and reverses 12 units back to main_stock
  const t2 = new Date(Date.now() - 1500);
  const cancelBatch = mr1Db.batch();
  cancelBatch.update(mr1Db.collection("pob_orders").doc("pob_inv_1"), {
    status: "CANCELLED",
    stockReversed: true,
    cancelledReason: "Party postponed order",
    cancelledByUid: MR1_UID,
    cancelledAt: t2,
    updatedAt: t2,
  });
  cancelBatch.update(mr1Db.collection("main_stock").doc("VR-01"), {
    availableStock: 100,
    totalPobDeductedQty: 0,
    lastTransactionId: "pob_rev_pob_inv_1_VR-01",
    lastTransactionType: "POB_REVERSAL",
    lastReferenceId: "pob_inv_1",
    updatedByUid: MR1_UID,
    updatedByName: "Dayanand Hatkar",
    updatedAt: t2,
  });
  cancelBatch.set(mr1Db.collection("stock_ledger").doc("pob_rev_pob_inv_1_VR-01"), {
    productCode: "VR-01",
    productName: "Dhanwantharam Thailam (200ml)",
    transactionType: "POB_REVERSAL",
    referenceId: "pob_inv_1",
    referenceType: "POB_ORDER",
    mrId: "mr_dayanand",
    mrName: "Dayanand Hatkar",
    partyOrSupplierName: "Ayurveda Medicals",
    openingBalance: 88,
    quantityChange: 12,
    closingBalance: 100,
    freeQtyIncluded: 0,
    performedByUid: MR1_UID,
    performedByName: "Dayanand Hatkar",
    transactionDate: "2026-12-17",
    monthKey: "2026-12",
    remarks: "POB Cancelled",
    createdAt: t2,
  });
  await assertSucceeds(cancelBatch.commit());

  // Terminal CANCELLED POB cannot be reopened or edited by MR1
  await assertFails(
    mr1Db.collection("pob_orders").doc("pob_inv_1").update({
      status: "CONFIRMED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Company Purchase Bills & Month-End Reconciliations: ASM-only access and one-time approval lock", async () => {
  await seedUserProfilesAndBindings();
  const adminDb = adminContext().firestore();
  const mr1Db = mr1Context().firestore();
  const now = new Date(Date.now() - 4000);
  const billHash = "1".repeat(64);
  const recHash = "2".repeat(64);

  // MR cannot read or create purchase bills or stock reconciliations
  await assertFails(mr1Db.collection("company_purchase_bills").get());
  await assertFails(mr1Db.collection("stock_reconciliations").get());
  await assertFails(
    mr1Db.collection("company_purchase_bills").doc("bill_mr").set({
      ownerUid: MR1_UID,
      uploadedByName: "Dayanand Hatkar",
      uploadedByEmail: MR1_EMAIL,
      uploadDate: "2026-12-17",
      billDate: "2026-12-17",
      monthKey: "2026-12",
      supplierName: "Vaidyaratnam Depot",
      invoiceNumber: "INV-001",
      sourceFileName: "bill.pdf",
      sourceMimeType: "application/pdf",
      documentHash: billHash,
      items: [{ productCode: "VR-01", productName: "Dhanwantharam Thailam", purchaseQty: 10, freeQty: 2, totalQty: 12 }],
      totalPurchaseQty: 10,
      totalFreeQty: 2,
      totalQuantity: 12,
      totalAmount: 1920.0,
      approvalStatus: "PENDING_APPROVAL",
      stockApplied: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // ASM Admin uploads bill as PENDING_APPROVAL (stockApplied must be false)
  await assertSucceeds(
    adminDb.collection("company_purchase_bills").doc("bill_1").set({
      ownerUid: ADMIN_UID,
      uploadedByName: "Prashant Hatkar",
      uploadedByEmail: ADMIN_EMAIL,
      uploadDate: "2026-12-17",
      billDate: "2026-12-17",
      monthKey: "2026-12",
      supplierName: "Vaidyaratnam Oushadhasala Depot",
      invoiceNumber: "VO-2026-101",
      sourceFileName: "bill.pdf",
      sourceMimeType: "application/pdf",
      documentHash: billHash,
      items: [{ productCode: "VR-01", productName: "Dhanwantharam Thailam", purchaseQty: 50, freeQty: 5, totalQty: 55 }],
      totalPurchaseQty: 50,
      totalFreeQty: 5,
      totalQuantity: 55,
      totalAmount: 9600.0,
      approvalStatus: "PENDING_APPROVAL",
      stockApplied: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // ASM Admin approves bill once; second approval/mutation fails
  const tApprove = new Date(Date.now() - 2000);
  await assertSucceeds(
    adminDb.collection("company_purchase_bills").doc("bill_1").update({
      approvalStatus: "APPROVED",
      stockApplied: true,
      approvedByUid: ADMIN_UID,
      approvedByName: "Prashant Hatkar",
      approvedAt: tApprove,
      updatedAt: tApprove,
    })
  );
  await assertFails(
    adminDb.collection("company_purchase_bills").doc("bill_1").update({
      approvalStatus: "REJECTED",
      stockApplied: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(adminDb.collection("company_purchase_bills").doc("bill_1").delete());

  // ASM Admin uploads Month-End Stock Reconciliation as PENDING_APPROVAL and approves once
  await assertSucceeds(
    adminDb.collection("stock_reconciliations").doc("rec_1").set({
      ownerUid: ADMIN_UID,
      uploadedByName: "Prashant Hatkar",
      uploadedByEmail: ADMIN_EMAIL,
      uploadDate: "2026-12-17",
      statementDate: "2026-12-17",
      monthKey: "2026-12",
      stockistName: "Vaidyaratnam Depot Pune",
      sourceFileName: "month_end.jpg",
      sourceMimeType: "image/jpeg",
      documentHash: recHash,
      items: [{ productCode: "VR-01", productName: "Dhanwantharam Thailam", systemStock: 100, physicalStock: 97, stockDifference: -3, status: "SHORTAGE" }],
      matchedCount: 0,
      shortageCount: 1,
      excessCount: 0,
      totalNetDifference: -3,
      approvalStatus: "PENDING_APPROVAL",
      stockAdjusted: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("stock_reconciliations").doc("rec_1").update({
      approvalStatus: "APPROVED",
      stockAdjusted: true,
      approvedByUid: ADMIN_UID,
      approvedByName: "Prashant Hatkar",
      approvedAt: tApprove,
      updatedAt: tApprove,
    })
  );
  await assertFails(adminDb.collection("stock_reconciliations").doc("rec_1").delete());
});

test("Stockists enforce ASM full access, MR-wise isolation, duplicate-check queries, and field validation", async () => {
  await seedUserProfilesAndBindings();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = adminContext().firestore();
  const spoofDb = spoofedAdminContext().firestore();
  const mr1Db = mr1Context().firestore();
  const mr2Db = mr2Context().firestore();
  const intruderDb = intruderContext().firestore();
  const now = new Date(Date.now() - 2000);

  const dayPayload = {
    ownerUid: ADMIN_UID,
    mrId: "mr_dayanand",
    mrName: "Dayanand Hatkar",
    stockistName: "Dhanwantari Agency",
    ownerName: "Rajesh Kulkarni",
    mobile: "9876543210",
    address: "Pune West",
    status: "ACTIVE",
    normalizedKey: "mr_dayanand_dhanwantari_agency_9876543210",
    month: "2026-12",
    financialYear: "FY 2026-27",
    createdAt: now,
    updatedAt: now,
  };

  // Unauthenticated and spoofed admin denied
  await assertFails(unauthDb.collection("stockists").doc("st_1").set(dayPayload));
  await assertFails(spoofDb.collection("stockists").doc("st_1").set(dayPayload));
  await assertFails(intruderDb.collection("stockists").doc("st_1").set(dayPayload));

  // ASM Admin can run duplicate-check query, create, list all, update, and delete
  await assertSucceeds(
    adminDb.collection("stockists")
      .where("mrId", "==", "mr_dayanand")
      .where("normalizedKey", "==", dayPayload.normalizedKey)
      .get()
  );
  await assertSucceeds(adminDb.collection("stockists").doc("st_day_1").set(dayPayload));
  await assertSucceeds(
    adminDb.collection("stockists").doc("st_sur_1").set({
      ...dayPayload,
      mrId: "mr_suresh",
      mrName: "Suresh Ghorpade",
      stockistName: "Charaka Depot",
      normalizedKey: "mr_suresh_charaka_depot_9876500000",
      mobile: "9876500000",
    })
  );
  await assertSucceeds(adminDb.collection("stockists").get());
  await assertSucceeds(
    adminDb.collection("stockists").doc("st_day_1").update({
      stockistName: "Dhanwantari Agency Pvt",
      status: "INACTIVE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Invalid create and update payloads rejected
  await assertFails(
    adminDb.collection("stockists").doc("st_bad").set({ ...dayPayload, stockistName: "A" })
  );
  await assertFails(
    adminDb.collection("stockists").doc("st_bad2").set({ ...dayPayload, status: "UNKNOWN" })
  );
  await assertFails(
    adminDb.collection("stockists").doc("st_day_1").update({
      stockistName: "X",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // MR1 (Dayanand) can create/query/list/update own slot only; cannot access Suresh or delete
  await assertSucceeds(
    mr1Db.collection("stockists")
      .where("mrId", "==", "mr_dayanand")
      .where("normalizedKey", "==", "mr_dayanand_pune_ayur_9123456789")
      .get()
  );
  await assertSucceeds(
    mr1Db.collection("stockists").doc("st_day_2").set({
      ...dayPayload,
      ownerUid: MR1_UID,
      stockistName: "Pune Ayur",
      mobile: "9123456789",
      normalizedKey: "mr_dayanand_pune_ayur_9123456789",
    })
  );
  await assertSucceeds(mr1Db.collection("stockists").where("mrId", "==", "mr_dayanand").get());
  await assertFails(mr1Db.collection("stockists").get());
  await assertFails(mr1Db.collection("stockists").doc("st_sur_1").get());
  await assertFails(
    mr1Db.collection("stockists").doc("st_cross").set({
      ...dayPayload,
      ownerUid: MR1_UID,
      mrId: "mr_suresh",
    })
  );
  await assertFails(
    mr2Db.collection("stockists").doc("st_day_2").update({
      address: "Tampered",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(mr1Db.collection("stockists").doc("st_day_2").delete());
  await assertSucceeds(mr2Db.collection("stockists").where("mrId", "==", "mr_suresh").get());
  await assertSucceeds(adminDb.collection("stockists").doc("st_day_2").delete());
});

test("Primary Orders PDF Upload & Stockist Stocks: invoice metadata, dedup queries, MR isolation", async () => {
  await seedUserProfilesAndBindings();
  const mr1Db = mr1Context().firestore();
  const mr2Db = mr2Context().firestore();
  const adminDb = adminContext().firestore();
  const ts = new Date(Date.now() - 2000);

  const poPayload = {
    ownerUid: MR1_UID,
    mrId: "mr_dayanand",
    mrName: "Dayanand Hatkar",
    stockistId: "st_day_1",
    stockistName: "Dhanwantari Agency",
    orderDate: "2026-12-19",
    month: "2026-12",
    financialYear: "2026-27",
    items: [
      {
        productId: "swasamitram",
        packSizeId: "200ml",
        productCode: "SW-200",
        productName: "Swasamitram",
        packSizeLabel: "200 ml",
        batchNumber: "B-26A12",
        quantity: 12,
        rate: 160.0,
        total: 1920.0,
      },
    ],
    totalQuantity: 12,
    totalAmount: 1920.0,
    status: "CONFIRMED",
    sourceDocumentHash: "sha256_pdf_bill_001",
    invoiceNumber: "INV-2026-884",
    normalizedInvoiceKey: "st_day_1__inv_2026_884",
    supplierName: "Vaidyaratnam Depot Pune",
    sourceFileName: "bill_dec.pdf",
    sourcePdfPath: "/data/user/0/app/files/purchase_bill_pdfs/st_day_1_inv_2026_884.pdf",
    sourceMimeType: "application/pdf",
    sourcePageCount: 3,
    batchSummary: "B-26A12",
    remarks: "Uploaded via Purchase Bill PDF",
    createdAt: ts,
    updatedAt: ts,
  };

  // Dedup queries for both hash and normalizedInvoiceKey succeed for owning MR
  await assertSucceeds(
    mr1Db.collection("primary_orders")
      .where("mrId", "==", "mr_dayanand")
      .where("sourceDocumentHash", "==", "sha256_pdf_bill_001")
      .get()
  );
  await assertSucceeds(
    mr1Db.collection("primary_orders")
      .where("mrId", "==", "mr_dayanand")
      .where("normalizedInvoiceKey", "==", "st_day_1__inv_2026_884")
      .get()
  );

  // Owning MR creates primary order with PDF metadata + stockist_stocks entry
  await assertSucceeds(mr1Db.collection("primary_orders").doc("po_pdf_1").set(poPayload));
  await assertSucceeds(
    mr1Db.collection("stockist_stocks").doc("st_day_1_swasamitram_200ml_2026_12").set({
      ownerUid: MR1_UID,
      mrId: "mr_dayanand",
      mrName: "Dayanand Hatkar",
      stockistId: "st_day_1",
      stockistName: "Dhanwantari Agency",
      productId: "swasamitram",
      packSizeId: "200ml",
      productCode: "SW-200",
      productName: "Swasamitram",
      packSizeLabel: "200 ml",
      month: "2026-12",
      financialYear: "2026-27",
      openingQty: 5,
      openingValue: 800.0,
      primaryPurchaseQty: 12,
      primaryPurchaseValue: 1920.0,
      secondarySalesQty: 0,
      secondarySalesValue: 0.0,
      pobQty: 0,
      pobValue: 0.0,
      closingQty: 17,
      closingValue: 2720.0,
      unitRate: 160.0,
      carriedForwardFromMonth: "",
      lastSaleDate: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // MR2 cannot read, query, or mutate MR1's order or stock
  await assertFails(mr2Db.collection("primary_orders").doc("po_pdf_1").get());
  await assertFails(mr2Db.collection("stockist_stocks").doc("st_day_1_swasamitram_200ml_2026_12").get());
  await assertFails(
    mr2Db.collection("primary_orders").where("mrId", "==", "mr_dayanand").get()
  );
  await assertFails(
    mr2Db.collection("primary_orders").doc("po_cross").set({ ...poPayload, ownerUid: MR2_UID })
  );

  // >50 line items blocked by rules
  const tooManyItems = Array.from({ length: 51 }, (_, i) => ({
    ...poPayload.items[0],
    productCode: `SW-${i}`,
  }));
  await assertFails(
    mr1Db.collection("primary_orders").doc("po_too_big").set({ ...poPayload, items: tooManyItems })
  );

  // ASM Admin sees and deletes test docs
  await assertSucceeds(adminDb.collection("primary_orders").doc("po_pdf_1").get());
  await assertSucceeds(adminDb.collection("stockist_stocks").doc("st_day_1_swasamitram_200ml_2026_12").get());
  await assertSucceeds(adminDb.collection("primary_orders").doc("po_pdf_1").delete());
  await assertSucceeds(adminDb.collection("stockist_stocks").doc("st_day_1_swasamitram_200ml_2026_12").delete());
});

test("App Releases: team read-only, ASM Admin validated create/update/delete, unauthenticated denied", async () => {
  await seedUserProfilesAndBindings();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = adminContext().firestore();
  const spoofDb = spoofedAdminContext().firestore();
  const mr1Db = mr1Context().firestore();
  const intruderDb = intruderContext().firestore();

  const validRelease = {
    appName: "Vaidyaratnam ASM",
    versionName: "1.0.3",
    buildNumber: 3,
    apkFileName: "Vaidyaratnam_ASM_v1.0.3.apk",
    storagePath: "apk_releases/Vaidyaratnam_ASM_v1.0.3.apk",
    downloadUrl: "https://firebasestorage.googleapis.com/v0/b/gen-lang-client-0967000526.firebasestorage.app/o/apk_releases%2FVaidyaratnam_ASM_v1.0.3.apk?alt=media",
    apkFileSizeBytes: 32120278,
    sha256: "b9b0d6d0731d53c34cfca6e2d898361190c4c0190d6dd7ac09dbd21f1b950002",
    whatsNew: ["Direct Firebase Storage APK hosting", "Update Available banner"],
    lastUpdatedDate: "2026-12-21",
    isLatest: true,
    uploadedByUid: ADMIN_UID,
    uploadedByEmail: ADMIN_EMAIL,
    createdAtMillis: Date.now(),
  };

  // Unauthenticated, spoofed admin, intruder, and MR cannot create releases
  await assertFails(unauthDb.collection("app_releases").doc("v1_0_3_b3").set(validRelease));
  await assertFails(spoofDb.collection("app_releases").doc("v1_0_3_b3").set(validRelease));
  await assertFails(intruderDb.collection("app_releases").doc("v1_0_3_b3").set({
    ...validRelease,
    uploadedByUid: INTRUDER_UID,
  }));
  await assertFails(mr1Db.collection("app_releases").doc("v1_0_3_b3").set({
    ...validRelease,
    uploadedByUid: MR1_UID,
  }));

  // Invalid payloads rejected even for verified ASM Admin
  await assertFails(adminDb.collection("app_releases").doc("v1_0_3_b3").set({
    ...validRelease,
    apkFileName: "evil.exe",
    storagePath: "apk_releases/evil.exe",
  }));
  await assertFails(adminDb.collection("app_releases").doc("v1_0_3_b3").set({
    ...validRelease,
    downloadUrl: "http://insecure.example.com/Vaidyaratnam_ASM_v1.0.3.apk",
  }));
  await assertFails(adminDb.collection("app_releases").doc("v1_0_3_b3").set({
    ...validRelease,
    sha256: "short",
  }));
  await assertFails(adminDb.collection("app_releases").doc("v1_0_3_b3").set({
    ...validRelease,
    apkFileSizeBytes: 200 * 1024 * 1024,
  }));

  // Verified ASM Admin creates valid release
  await assertSucceeds(adminDb.collection("app_releases").doc("v1_0_3_b3").set(validRelease));

  // Unauthenticated and intruder cannot read; active MR and Admin can read & list
  await assertFails(unauthDb.collection("app_releases").doc("v1_0_3_b3").get());
  await assertFails(unauthDb.collection("app_releases").get());
  await assertFails(intruderDb.collection("app_releases").doc("v1_0_3_b3").get());
  await assertSucceeds(mr1Db.collection("app_releases").doc("v1_0_3_b3").get());
  await assertSucceeds(mr1Db.collection("app_releases").get());
  await assertSucceeds(adminDb.collection("app_releases").get());

  // MR cannot update or delete release
  await assertFails(mr1Db.collection("app_releases").doc("v1_0_3_b3").update({ isLatest: false }));
  await assertFails(mr1Db.collection("app_releases").doc("v1_0_3_b3").delete());

  // Admin can archive (update isLatest=false) and delete archived release
  await assertSucceeds(adminDb.collection("app_releases").doc("v1_0_3_b3").update({ isLatest: false }));
  await assertSucceeds(adminDb.collection("app_releases").doc("v1_0_3_b3").delete());
});


