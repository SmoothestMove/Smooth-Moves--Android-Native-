import { initializeApp } from "https://www.gstatic.com/firebasejs/11.3.1/firebase-app.js";
import {
  connectAuthEmulator,
  getAuth,
  GoogleAuthProvider,
  onAuthStateChanged,
  signInWithEmailAndPassword,
  signInWithPopup,
  signOut,
} from "https://www.gstatic.com/firebasejs/11.3.1/firebase-auth.js";
import {
  connectFunctionsEmulator,
  getFunctions,
  httpsCallable,
} from "https://www.gstatic.com/firebasejs/11.3.1/firebase-functions.js";

const DEFAULT_FUNCTIONS_REGION = "us-central1";

const statusBanner = document.getElementById("status-banner");
const authSection = document.getElementById("auth-section");
const confirmSection = document.getElementById("confirm-section");
const doneSection = document.getElementById("done-section");
const signedInSummary = document.getElementById("signed-in-summary");

const emailForm = document.getElementById("email-form");
const emailInput = document.getElementById("email-input");
const passwordInput = document.getElementById("password-input");
const emailSignInBtn = document.getElementById("email-signin-btn");
const googleSignInBtn = document.getElementById("google-signin-btn");

const confirmInput = document.getElementById("confirm-input");
const deleteBtn = document.getElementById("delete-btn");
const signOutBtn = document.getElementById("signout-btn");

let accountDeleted = false;

function showBanner(message, kind = "error") {
  statusBanner.textContent = message;
  statusBanner.className = `banner banner-${kind}`;
}

function clearBanner() {
  statusBanner.textContent = "";
  statusBanner.className = "banner hidden";
}

function isLocalEmulatorHost() {
  const host = window.location.hostname;
  return host === "127.0.0.1" || host === "localhost";
}

async function loadFirebaseConfig() {
  try {
    const response = await fetch("/__/firebase/init.json", { cache: "no-store" });
    if (response.ok) {
      return await response.json();
    }
  } catch {
    // Fallback for local emulator when init.json is unavailable
  }
  if (isLocalEmulatorHost()) {
    return {
      apiKey: "emulator-local-only-not-a-cloud-key",
      authDomain: "localhost",
      projectId: "demo-smoothmoves",
    };
  }
  throw new Error("Firebase Hosting configuration could not be loaded.");
}

function friendlyAuthError(err) {
  const code = err?.code || "";
  if (code.includes("invalid-credential") || code.includes("wrong-password") || code.includes("user-not-found")) {
    return "That email or password did not match an account.";
  }
  if (code.includes("invalid-email")) {
    return "Enter a valid email address.";
  }
  if (code.includes("popup-closed-by-user")) {
    return "Google sign-in was cancelled.";
  }
  if (code.includes("network-request-failed")) {
    return "Network connection failed. Check your internet connection and try again.";
  }
  return "Sign-in could not be completed. Please try again.";
}

async function bootstrap() {
  let config;
  try {
    config = await loadFirebaseConfig();
  } catch {
    showBanner("Account deletion is not yet configured for this environment.", "error");
    emailSignInBtn.disabled = true;
    googleSignInBtn.disabled = true;
    return;
  }

  const region = config.functionsRegion || DEFAULT_FUNCTIONS_REGION;
  const app = initializeApp(config);
  const auth = getAuth(app);
  const functions = getFunctions(app, region);

  if (isLocalEmulatorHost()) {
    connectAuthEmulator(auth, "http://127.0.0.1:9099", { disableWarnings: true });
    connectFunctionsEmulator(functions, "127.0.0.1", 5001);
  }

  const callDeleteAccount = httpsCallable(functions, "deleteAccount");

  onAuthStateChanged(auth, (user) => {
    if (accountDeleted) {
      authSection.classList.add("hidden");
      confirmSection.classList.add("hidden");
      doneSection.classList.remove("hidden");
      return;
    }

    if (user) {
      const label = user.email || user.displayName || "your Smooth Moves account";
      signedInSummary.textContent = `Signed in as ${label}.`;
      authSection.classList.add("hidden");
      confirmSection.classList.remove("hidden");
      confirmInput.value = "";
      deleteBtn.disabled = true;
    } else {
      confirmSection.classList.add("hidden");
      authSection.classList.remove("hidden");
    }
  });

  confirmInput.addEventListener("input", () => {
    deleteBtn.disabled = confirmInput.value.trim() !== "DELETE";
  });

  emailForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    clearBanner();

    const email = emailInput.value.trim();
    const password = passwordInput.value;
    if (!email || !password) {
      showBanner("Enter both your email address and password.", "error");
      return;
    }

    emailSignInBtn.disabled = true;
    googleSignInBtn.disabled = true;
    try {
      await signInWithEmailAndPassword(auth, email, password);
      passwordInput.value = "";
    } catch (err) {
      showBanner(friendlyAuthError(err), "error");
    } finally {
      emailSignInBtn.disabled = false;
      googleSignInBtn.disabled = false;
    }
  });

  googleSignInBtn.addEventListener("click", async () => {
    clearBanner();
    emailSignInBtn.disabled = true;
    googleSignInBtn.disabled = true;
    try {
      const provider = new GoogleAuthProvider();
      provider.setCustomParameters({ prompt: "select_account" });
      await signInWithPopup(auth, provider);
    } catch (err) {
      showBanner(friendlyAuthError(err), "error");
    } finally {
      emailSignInBtn.disabled = false;
      googleSignInBtn.disabled = false;
    }
  });

  signOutBtn.addEventListener("click", async () => {
    clearBanner();
    await signOut(auth);
  });

  deleteBtn.addEventListener("click", async () => {
    if (confirmInput.value.trim() !== "DELETE") {
      return;
    }
    clearBanner();
    deleteBtn.disabled = true;
    signOutBtn.disabled = true;

    try {
      await callDeleteAccount({});
      accountDeleted = true;
      try {
        await signOut(auth);
      } catch {
        // User record was already deleted on the server.
      }
      authSection.classList.add("hidden");
      confirmSection.classList.add("hidden");
      doneSection.classList.remove("hidden");
      showBanner("Your Smooth Moves account has been permanently deleted.", "success");
    } catch (err) {
      const code = err?.code || "";
      if (code.includes("failed-precondition")) {
        await signOut(auth);
        showBanner(
          "For your security, deleting an account requires signing in within the last 5 minutes. Please sign in again below and retry.",
          "info",
        );
      } else if (code.includes("unauthenticated")) {
        await signOut(auth);
        showBanner("Your session expired. Please sign in again to continue.", "info");
      } else {
        showBanner("Could not complete account deletion right now. Please check your connection and try again.", "error");
        deleteBtn.disabled = confirmInput.value.trim() !== "DELETE";
      }
    } finally {
      signOutBtn.disabled = false;
    }
  });
}

bootstrap();
