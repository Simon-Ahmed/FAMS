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
  try {
    await db.collection("users").doc(newUid).set({
      uid: newUid,
      fullName,
      email,
      phone,
      role,
      studentId,
      teacherId,
      specialization,
      sectionId,
      mustChangePassword: true,
      createdAt: FieldValue.serverTimestamp(),
      createdBy: callerUid,
    });
  } catch (firestoreError) {
    try {
      await admin.auth().deleteUser(newUid);
    } catch (cleanupError) {
      // Best-effort compensation if Firestore write fails.
    }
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
