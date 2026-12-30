import type { Timestamp } from "firebase/firestore";

export const ADMIN_EMAIL = "tiktokamadou2000@gmail.com";
export const ONLINE_THRESHOLD_MS = 5 * 60 * 1000;

export type AppLang = "ar" | "fr";
export type AdminRoute = "overview" | "messages" | "devices";

export interface DeviceRecord {
  deviceId: string;
  userId: string;
  userEmail: string;
  deviceName: string;
  platform: string;
  syncEnabled: boolean;
  revoked: boolean;
  messageCount: number;
  lastSeen?: Timestamp | null;
  createdAt?: Timestamp | null;
}

export interface SyncedMessage {
  messageId: string;
  deviceId: string;
  deviceName: string;
  userId: string;
  sender: string;
  body: string;
  receivedAt: number;
  syncedAt?: Timestamp | null;
  readStatus: "unread" | "read";
  sourceApp?: string;
  packageName?: string;
}
