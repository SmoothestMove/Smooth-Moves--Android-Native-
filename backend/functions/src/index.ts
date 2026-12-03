import { getApps, initializeApp } from "firebase-admin/app";

if (getApps().length === 0) {
  initializeApp();
}

export {
  createMove,
  joinMove,
  rotateJoinCode,
  removeMember,
  leaveMove,
  deleteMove,
} from "./moves";

export { updateDisplayName, deleteAccount } from "./account";
