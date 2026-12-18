const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";

const CUSTOMER_UID = "customer_1";
const OTHER_CUSTOMER_UID = "customer_2";
const BILL_OFFICER_UID = "officer_1";
const TECH_UID = "tech_1";
const OTHER_TECH_UID = "tech_2";
const MANAGER_UID = "manager_1";
const ADMIN_UID = "admin_1";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

async function seedRoles() {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      fullName: "Chaltu Gemechu",
      email: "chaltu@example.com",
      phone: "0911000001",
      kebeleAddress: "Kebele 02, Robe",
      customerNumber: "RW-1001",
      meterNumber: "MTR-1001",
      role: "CUSTOMER",
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(BILL_OFFICER_UID).set({
      userId: BILL_OFFICER_UID,
      fullName: "Beka Tadesse",
      email: "beka@rwsso.et",
      role: "BILL_OFFICER",
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(TECH_UID).set({
      userId: TECH_UID,
      fullName: "Dawit Alemu",
      email: "dawit@rwsso.et",
      role: "MAINTENANCE_EMPLOYEE",
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(MANAGER_UID).set({
      userId: MANAGER_UID,
      fullName: "Tolosa Negeri",
      email: "tolosa@rwsso.et",
      role: "MANAGER",
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      fullName: "Abdeta Bayissa",
      email: "abdetabayissa80@gmail.com",
      role: "ADMIN",
      active: true,
      createdAt: now,
      updatedAt: now,
    });
  });
}

test("Unauthenticated users are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(CUSTOMER_UID).get());
  await assertFails(unauth.collection("maintenance_requests").get());
  await assertFails(unauth.collection("meter_readings").get());
  await assertFails(unauth.collection("bills").get());
  await assertFails(unauth.collection("settings").doc("tariff").get());
});

test("Customer registration prevents role escalation and isolates PII", async () => {
  const now = new Date(Date.now() - 1000);
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID, { email: "cust@example.com", email_verified: true }).firestore();

  // Self-registering as ADMIN must fail
  await assertFails(
    custDb.collection("users").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      fullName: "Attacker",
      email: "cust@example.com",
      role: "ADMIN",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Self-registering as CUSTOMER succeeds
  await assertSucceeds(
    custDb.collection("users").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      fullName: "Abebe Bikila",
      email: "cust@example.com",
      phone: "0911223344",
      kebeleAddress: "Kebele 01, Robe",
      customerNumber: "RW-2021",
      meterNumber: "MTR-2021",
      role: "CUSTOMER",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Customer cannot change own role on update
  await assertFails(
    custDb.collection("users").doc(CUSTOMER_UID).update({
      role: "ADMIN",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Another user cannot read customer's PII
  const otherDb = testEnv.authenticatedContext(OTHER_CUSTOMER_UID).firestore();
  await assertFails(otherDb.collection("users").doc(CUSTOMER_UID).get());
  await assertFails(otherDb.collection("users").get());
});

test("Bootstrapped Admin email requires email_verified == true", async () => {
  const now = new Date(Date.now() - 1000);
  const spoofDb = testEnv.authenticatedContext("spoof_uid", {
    email: "abdetabayissa80@gmail.com",
    email_verified: false,
  }).firestore();

  await assertFails(
    spoofDb.collection("users").doc("spoof_uid").set({
      userId: "spoof_uid",
      fullName: "Spoof",
      email: "abdetabayissa80@gmail.com",
      role: "ADMIN",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  const realAdminDb = testEnv.authenticatedContext("real_admin_uid", {
    email: "abdetabayissa80@gmail.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    realAdminDb.collection("users").doc("real_admin_uid").set({
      userId: "real_admin_uid",
      fullName: "Abdeta Bayissa",
      email: "abdetabayissa80@gmail.com",
      role: "ADMIN",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Maintenance request lifecycle: Customer create, Manager assign, Employee update, terminal lock", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 2000);
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const mgrDb = testEnv.authenticatedContext(MANAGER_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();
  const otherTechDb = testEnv.authenticatedContext(OTHER_TECH_UID).firestore();
  const otherCustDb = testEnv.authenticatedContext(OTHER_CUSTOMER_UID).firestore();

  // Customer creates valid request (no @DocumentId id field, status PENDING)
  await assertSucceeds(
    custDb.collection("maintenance_requests").doc("req_1").set({
      customerId: CUSTOMER_UID,
      customerName: "Chaltu Gemechu",
      customerPhone: "0911000001",
      kebeleAddress: "Kebele 02, Robe",
      meterNumber: "MTR-1001",
      category: "PIPE_LEAK",
      urgency: "HIGH",
      title: "Main pipe leak near gate",
      description: "Water is leaking continuously from the main valve.",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Scoped customer query succeeds, unfiltered fails for customer
  await assertSucceeds(custDb.collection("maintenance_requests").where("customerId", "==", CUSTOMER_UID).get());
  await assertFails(custDb.collection("maintenance_requests").get());
  await assertFails(otherCustDb.collection("maintenance_requests").doc("req_1").get());

  // Manager lists all requests & assigns to Maintenance Employee
  await assertSucceeds(mgrDb.collection("maintenance_requests").get());
  await assertSucceeds(
    mgrDb.collection("maintenance_requests").doc("req_1").update({
      assignedEmployeeId: TECH_UID,
      assignedEmployeeName: "Dawit Alemu",
      assignedById: MANAGER_UID,
      managerNotes: "Inspect valve seal immediately.",
      status: "ASSIGNED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Unassigned technician cannot view or update
  await assertFails(otherTechDb.collection("maintenance_requests").doc("req_1").get());
  await assertFails(
    otherTechDb.collection("maintenance_requests").doc("req_1").update({
      status: "IN_PROGRESS",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Assigned technician queries and updates status to IN_PROGRESS then COMPLETED
  await assertSucceeds(techDb.collection("maintenance_requests").where("assignedEmployeeId", "==", TECH_UID).get());
  await assertSucceeds(
    techDb.collection("maintenance_requests").doc("req_1").update({
      status: "IN_PROGRESS",
      resolutionNotes: "Shut off supply and replacing gasket.",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    techDb.collection("maintenance_requests").doc("req_1").update({
      status: "COMPLETED",
      resolutionNotes: "Valve gasket replaced and tested.",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Terminal state locked against non-admin updates
  await assertFails(
    techDb.collection("maintenance_requests").doc("req_1").update({
      status: "IN_PROGRESS",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Meter reading photo & Billing workflow: Customer submits photo, Bill Officer creates bill & marks paid", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 2000);
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const officerDb = testEnv.authenticatedContext(BILL_OFFICER_UID).firestore();
  const otherCustDb = testEnv.authenticatedContext(OTHER_CUSTOMER_UID).firestore();

  // Customer submits meter photo
  await assertSucceeds(
    custDb.collection("meter_readings").doc("mr_1").set({
      customerId: CUSTOMER_UID,
      customerName: "Chaltu Gemechu",
      customerNumber: "RW-1001",
      meterNumber: "MTR-1001",
      photoBase64: "data_base64_sample_jpeg_payload",
      customerNote: "December reading",
      status: "PENDING_REVIEW",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Customer cannot create a bill for themselves
  await assertFails(
    custDb.collection("bills").doc("bill_1").set({
      customerId: CUSTOMER_UID,
      customerName: "Chaltu Gemechu",
      meterNumber: "MTR-1001",
      billingPeriod: "Dec 2026",
      previousReading: 120,
      currentReading: 135,
      consumptionCubicMeters: 15,
      ratePerCubicMeter: 18,
      serviceCharge: 25,
      totalAmountEtb: 295,
      paymentStatus: "UNPAID",
      dueDateLabel: "2026-12-30",
      issuedById: CUSTOMER_UID,
      issuedByName: "Chaltu",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bill Officer views meter readings, creates bill, updates reading status to BILLED
  await assertSucceeds(officerDb.collection("meter_readings").get());
  await assertSucceeds(
    officerDb.collection("bills").doc("bill_1").set({
      customerId: CUSTOMER_UID,
      customerName: "Chaltu Gemechu",
      customerNumber: "RW-1001",
      meterNumber: "MTR-1001",
      readingId: "mr_1",
      billingPeriod: "Dec 2026",
      previousReading: 120,
      currentReading: 135,
      consumptionCubicMeters: 15,
      ratePerCubicMeter: 18,
      serviceCharge: 25,
      totalAmountEtb: 295,
      paymentStatus: "UNPAID",
      dueDateLabel: "2026-12-30",
      issuedById: BILL_OFFICER_UID,
      issuedByName: "Beka Tadesse",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    officerDb.collection("meter_readings").doc("mr_1").update({
      status: "BILLED",
      recordedReadingValue: 135,
      officerComment: "Clear reading verified.",
      reviewedById: BILL_OFFICER_UID,
      billId: "bill_1",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Customer views own bills; other customer denied
  await assertSucceeds(custDb.collection("bills").where("customerId", "==", CUSTOMER_UID).get());
  await assertFails(otherCustDb.collection("bills").where("customerId", "==", CUSTOMER_UID).get());

  // Bill Officer records office payment
  await assertSucceeds(
    officerDb.collection("bills").doc("bill_1").update({
      paymentStatus: "PAID",
      paymentReference: "RCPT-4490",
      paidAtLabel: "2026-12-18",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});
