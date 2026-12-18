/**
 * Import function triggers from their respective submodules:
 *
 * const {onCall} = require("firebase-functions/v2/https");
 * const {onDocumentWritten} = require("firebase-functions/v2/firestore");
 *
 * See a full list of supported triggers at https://firebase.google.com/docs/functions
 */

const crypto = require("crypto");
const {setGlobalOptions} = require("firebase-functions");
const {onCall, HttpsError} = require("firebase-functions/v2/https");
const admin = require("firebase-admin");
const {FieldValue} = require("firebase-admin/firestore");

if (admin.apps.length === 0) {
  admin.initializeApp();
}

setGlobalOptions({maxInstances: 10});

const ALLOWED_ROLES = new Set(["student", "teacher"]);
const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/**
 * Normalizes a string input by trimming whitespace.
 * @param {*} value Raw input value.
 * @return {string} Trimmed string or empty string.
 */
function normalizeString(value) {
  return typeof value === "string" ? value.trim() : "";
}

/**
 * Normalizes an academic identifier for case-insensitive comparisons.
 * @param {*} value Raw identifier value.
 * @return {string} Trimmed, lowercase identifier or empty string.
 */
function normalizeIdentifier(value) {
  return normalizeString(value).toLowerCase();
}

/**
 * Returns the identifier field and reservation collection for a role.
 * @param {string} role User role.
 * @return {{field: string, collection: string, label: string}}
 * Identifier configuration.
 */
function identifierConfig(role) {
  return role === "student" ? {
    field: "studentId",
    collection: "studentIdRegistry",
    label: "Student ID",
  } : {
    field: "teacherId",
    collection: "teacherIdRegistry",
    label: "Teacher ID",
  };
}

/**
 * Produces a Firestore-safe key for a normalized identifier.
 * @param {string} value Normalized identifier.
 * @return {string} SHA-256 hex digest.
 */
function identifierKey(value) {
  return crypto.createHash("sha256").update(value).digest("hex");
}

/**
 * Rejects identifiers already present in active user profiles.
 * @param {*} db Firestore database.
 * @param {string} role User role.
 * @param {Object} config Identifier configuration.
 * @param {string} value Identifier value.
 * @return {Promise<void>}
 */
async function assertIdentifierAvailable(db, role, config, value) {
  const normalizedValue = normalizeIdentifier(value);
  if (!normalizedValue) return;

  const users = db.collection("users");
  const query = role === "student" ?
    users.where("role", "in", ["student", "class_rep"]) :
    users.where("role", "==", "teacher");
  const snapshot = await query.get();
  const alreadyUsed = snapshot.docs.some((doc) =>
    normalizeIdentifier(doc.get(config.field)) === normalizedValue,
  );
  if (alreadyUsed) {
    throw new HttpsError(
        "already-exists",
        `${config.label} is already in use.`,
    );
  }
}

/**
 * Generates a cryptographically random temporary password.
 * @return {string} 12-character temporary password.
 */
function generateTemporaryPassword() {
  const upper = "ABCDEFGHJKLMNPQRSTUVWXYZ";
  const lower = "abcdefghijkmnopqrstuvwxyz";
  const digits = "23456789";
  const symbols = "!@#$%&*?";
  const allChars = upper + lower + digits + symbols;

  const chars = [
    upper[crypto.randomInt(upper.length)],
    lower[crypto.randomInt(lower.length)],
    digits[crypto.randomInt(digits.length)],
    symbols[crypto.randomInt(symbols.length)],
  ];

  for (let i = chars.length; i < 12; i++) {
    chars.push(allChars[crypto.randomInt(allChars.length)]);
  }

  for (let i = chars.length - 1; i > 0; i--) {
    const j = crypto.randomInt(i + 1);
    const tmp = chars[i];
    chars[i] = chars[j];
    chars[j] = tmp;
  }

  return chars.join("");
}

/**
 * Maps Firebase Auth user creation errors to HttpsError.
 * @param {*} error Error thrown by admin.auth().createUser.
 * @return {HttpsError} Mapped callable error.
 */
function mapAuthCreateError(error) {
  const code = error && error.code ? error.code : "";
  if (code === "auth/email-already-exists") {
    return new HttpsError(
        "already-exists",
        "An account with this email already exists.",
    );
  }
  if (code === "auth/invalid-email" || code === "auth/invalid-password") {
    return new HttpsError(
        "invalid-argument",
        error.message || "Invalid email or password.",
    );
  }
  return new HttpsError("internal", "Failed to create authentication user.");
}

/**
 * Verifies the academic data required before provisioning an account.
 * @param {FirebaseFirestore} db Firestore database.
 * @param {string} role New user's role.
 * @param {string} sectionId Section used to enroll a student.
 */
async function assertAcademicReadiness(db, role, sectionId) {
  const activePeriodConfig = await db.collection("config")
      .doc("academicPeriod")
      .get();
  const activePeriodId = activePeriodConfig.get("activePeriodId");
  const legacyAcademicPeriodId =
    activePeriodConfig.get("legacyAcademicPeriodId");
  let activePeriod = null;
  if (typeof activePeriodId === "string" && activePeriodId) {
    activePeriod = await db.collection("academicPeriods")
        .doc(activePeriodId).get();
  }
  if (
    !activePeriod ||
    !activePeriod.exists ||
    activePeriod.get("isActive") !== true
  ) {
    throw new HttpsError(
        "failed-precondition",
        "Create and activate an academic year and term before " +
          "provisioning accounts.",
    );
  }

  const [allSectionsSnap, streamsSnap, subjectsSnap] = await Promise.all([
    db.collection("sections").get(),
    db.collection("academicStreams")
        .where("academicPeriodId", "==", activePeriodId).get(),
    db.collection("subjects").get(),
  ]);

  const sections = allSectionsSnap.docs.filter((section) => {
    const sectionPeriodId = section.data().academicPeriodId;
    return sectionPeriodId === activePeriodId ||
      (!sectionPeriodId && legacyAcademicPeriodId === activePeriodId);
  });
  if (sections.length === 0) {
    throw new HttpsError(
        "failed-precondition",
        "Create at least one section for the active term before " +
          "provisioning accounts.",
    );
  }
  if (streamsSnap.empty) {
    throw new HttpsError(
        "failed-precondition",
        "Create at least one stream for the active term before " +
          "provisioning accounts.",
    );
  }
  if (subjectsSnap.empty) {
    throw new HttpsError(
        "failed-precondition",
        "Add at least one course before provisioning accounts.",
    );
  }

  if (role !== "student") {
    return {academicPeriodId: activePeriodId, streamId: ""};
  }

  const selectedSection = sections.find((section) => section.id === sectionId);
  if (!sectionId || !selectedSection) {
    throw new HttpsError(
        "failed-precondition",
        "Select a section in the active term to enroll the student.",
    );
  }
  const sectionData = selectedSection.data();
  const isLegacySection = !sectionData.academicPeriodId &&
    legacyAcademicPeriodId === activePeriodId;
  const streamId = normalizeString(sectionData.streamId);
  const selectedStream = streamsSnap.docs.find(
      (stream) => stream.id === streamId,
  );
  if (!isLegacySection && !selectedStream) {
    throw new HttpsError(
        "failed-precondition",
        "The selected section must belong to a stream in the active term.",
    );
  }

  const [teachersSnap, assignmentsSnap, studentsSnap] = await Promise.all([
    db.collection("users").where("role", "==", "teacher").get(),
    db.collection("teacherSubjects").get(),
    db.collection("users").where("role", "in", ["student", "class_rep"]).get(),
  ]);
  const teacherIds = new Set(teachersSnap.docs.map((teacher) => teacher.id));
  const assignedSubjectIds = new Set(
      assignmentsSnap.docs
          .filter((assignment) => {
            const data = assignment.data();
            const matchesPeriod = data.academicPeriodId === activePeriodId ||
              (!data.academicPeriodId &&
                legacyAcademicPeriodId === activePeriodId);
            return matchesPeriod && teacherIds.has(data.teacherId);
          })
          .map((assignment) => assignment.data().subjectId),
  );
  const unassignedSubjects = subjectsSnap.docs.filter(
      (subject) => !assignedSubjectIds.has(subject.id),
  );
  if (unassignedSubjects.length > 0) {
    const names = unassignedSubjects.map(
        (subject) => normalizeString(subject.data().name) || subject.id,
    );
    const message = "Assign at least one teacher to every course before " +
      `provisioning students: ${names.join(", ")}.`;
    throw new HttpsError(
        "failed-precondition",
        message,
    );
  }

  const sectionIds = new Set(sections.map((section) => section.id));
  const termStudents = studentsSnap.docs.filter((student) => {
    const studentPeriodId = student.data().academicPeriodId;
    return studentPeriodId === activePeriodId ||
      (!studentPeriodId && legacyAcademicPeriodId === activePeriodId);
  });
  const unassignedStudents = termStudents.filter(
      (student) => !sectionIds.has(student.data().sectionId),
  );
  if (unassignedStudents.length > 0) {
    throw new HttpsError(
        "failed-precondition",
        "Assign all existing students to valid sections before " +
          "provisioning more accounts.",
    );
  }
  return {
    academicPeriodId: activePeriodId,
    streamId: isLegacySection ? "" : streamId,
  };
}

exports.createUserAccount = onCall(async (request) => {
  if (!request.auth || !request.auth.uid) {
    throw new HttpsError("unauthenticated", "Authentication is required.");
  }

  const callerUid = request.auth.uid;
  const db = admin.firestore();

  const callerSnap = await db.collection("users").doc(callerUid).get();
  const callerRole = callerSnap.exists ? callerSnap.data()?.role : null;
  if (!callerSnap.exists || callerRole !== "coordinator") {
    throw new HttpsError(
        "permission-denied",
        "Only coordinators can create user accounts.",
    );
  }

  const payload =
    request.data && typeof request.data === "object" ? request.data : {};

  const fullName = normalizeString(payload.fullName);
  const email = normalizeString(payload.email).toLowerCase();
  const phone = normalizeString(payload.phone);
  const role = normalizeString(payload.role);
  const studentId = normalizeString(payload.studentId);
  const teacherId = normalizeString(payload.teacherId);
  const specialization = normalizeString(payload.specialization);
  const sectionId = normalizeString(payload.sectionId);

  if (!fullName) {
    throw new HttpsError("invalid-argument", "fullName is required.");
  }
  if (!email || !EMAIL_REGEX.test(email)) {
    throw new HttpsError("invalid-argument", "A valid email is required.");
  }
  if (!ALLOWED_ROLES.has(role)) {
    throw new HttpsError(
        "invalid-argument",
        "role must be either 'student' or 'teacher'.",
    );
  }

  const identifier = role === "student" ? studentId : teacherId;
  const config = identifierConfig(role);
  const normalizedIdentifier = normalizeIdentifier(identifier);
  const reservationKey = normalizedIdentifier ?
    identifierKey(normalizedIdentifier) : "";
  await assertIdentifierAvailable(db, role, config, identifier);

  const enrollment = await assertAcademicReadiness(db, role, sectionId);

  const temporaryPassword = generateTemporaryPassword();

  let userRecord;
  try {
    userRecord = await admin.auth().createUser({
      email,
      password: temporaryPassword,
      displayName: fullName,
    });
  } catch (error) {
    throw mapAuthCreateError(error);
  }

  const newUid = userRecord.uid;
  const userRef = db.collection("users").doc(newUid);
  const registryRef = reservationKey ?
    db.collection(config.collection).doc(reservationKey) : null;
  try {
    await db.runTransaction(async (transaction) => {
      if (registryRef) {
        const reservation = await transaction.get(registryRef);
        if (reservation.exists) {
          throw new HttpsError(
              "already-exists",
              `${config.label} is already in use.`,
          );
        }
        transaction.create(registryRef, {
          uid: newUid,
          [config.field]: identifier,
          normalizedIdentifier,
          createdAt: FieldValue.serverTimestamp(),
        });
      }

      transaction.create(userRef, {
        uid: newUid,
        fullName,
        email,
        phone,
        role,
        studentId,
        teacherId,
        studentIdKey: role === "student" ? reservationKey : "",
        teacherIdKey: role === "teacher" ? reservationKey : "",
        specialization,
        sectionId,
        academicPeriodId: enrollment.academicPeriodId,
        streamId: enrollment.streamId,
        mustChangePassword: true,
        createdAt: FieldValue.serverTimestamp(),
        createdBy: callerUid,
      });
    });
  } catch (firestoreError) {
    try {
      await admin.auth().deleteUser(newUid);
    } catch (cleanupError) {
      console.error(
          "Failed to remove Auth user after profile creation failed.",
          cleanupError,
      );
    }
    if (firestoreError instanceof HttpsError) {
      throw firestoreError;
    }
    console.error(
        "Failed to create user profile in Firestore.",
        firestoreError,
    );
    throw new HttpsError(
        "internal",
        "Failed to create user profile in Firestore.",
    );
  }

  return {
    uid: newUid,
    email,
    fullName,
    role,
    temporaryPassword,
  };
});
