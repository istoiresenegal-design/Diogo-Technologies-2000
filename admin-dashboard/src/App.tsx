import React, { useEffect, useMemo, useState } from "react";
import {
  onAuthStateChanged,
  signInWithPopup,
  signOut,
  type User,
} from "firebase/auth";
import {
  collection,
  deleteDoc,
  doc,
  onSnapshot,
  orderBy,
  query,
  serverTimestamp,
  updateDoc,
} from "firebase/firestore";
import {
  CheckCheck,
  ChevronLeft,
  ChevronRight,
  LayoutDashboard,
  LogOut,
  MessageSquareText,
  RefreshCw,
  Search,
  ShieldCheck,
  Smartphone,
  Trash2,
  Wifi,
  WifiOff,
  X,
} from "lucide-react";
import { auth, db, googleProvider, isFirebaseConfigured } from "./lib/firebase";
import {
  ADMIN_EMAIL,
  ONLINE_THRESHOLD_MS,
  type AdminRoute,
  type AppLang,
  type DeviceRecord,
  type SyncedMessage,
} from "./types";

const PAGE_SIZE = 15;

export default function App() {
  const [lang, setLang] = useState<AppLang>("ar");
  const [route, setRoute] = useState<AdminRoute>("overview");
  const [user, setUser] = useState<User | null>(null);
  const [authLoading, setAuthLoading] = useState(true);
  const [authError, setAuthError] = useState<string | null>(null);

  const [devices, setDevices] = useState<DeviceRecord[]>([]);
  const [messages, setMessages] = useState<SyncedMessage[]>([]);
  const [dataError, setDataError] = useState<string | null>(null);

  // Filters & Pagination
  const [search, setSearch] = useState("");
  const [deviceFilter, setDeviceFilter] = useState<string>("all");
  const [dateFilter, setDateFilter] = useState<"all" | "today" | "7d">("all");
  const [page, setPage] = useState(0);
  const [activeMessage, setActiveMessage] = useState<SyncedMessage | null>(null);

  const isRtl = lang === "ar";
  const isVerifiedAdmin =
    Boolean(user) &&
    user?.email?.toLowerCase() === ADMIN_EMAIL &&
    Boolean(user?.emailVerified);

  useEffect(() => {
    document.documentElement.dir = isRtl ? "rtl" : "ltr";
    document.documentElement.lang = lang;
  }, [isRtl, lang]);

  useEffect(() => {
    const unsub = onAuthStateChanged(auth, (current) => {
      setUser(current);
      setAuthLoading(false);
    });
    return () => unsub();
  }, []);

  useEffect(() => {
    if (!isVerifiedAdmin) {
      setDevices([]);
      setMessages([]);
      return;
    }
    setDataError(null);
    const unsubDevices = onSnapshot(
      collection(db, "devices"),
      (snap) => {
        const list = snap.docs.map((d) => d.data() as DeviceRecord);
        setDevices(list);
      },
      (err) => setDataError(err.message)
    );
    const unsubMessages = onSnapshot(
      query(collection(db, "messages"), orderBy("receivedAt", "desc")),
      (snap) => {
        const list = snap.docs.map((d) => d.data() as SyncedMessage);
        setMessages(list);
      },
      (err) => setDataError(err.message)
    );
    return () => {
      unsubDevices();
      unsubMessages();
    };
  }, [isVerifiedAdmin]);

  const stats = useMemo(() => {
    const now = Date.now();
    const startOfToday = new Date();
    startOfToday.setHours(0, 0, 0, 0);
    const online = devices.filter((d) => {
      const last = d.lastSeen?.toMillis?.() ?? 0;
      return !d.revoked && now - last < ONLINE_THRESHOLD_MS;
    }).length;
    const today = messages.filter((m) => m.receivedAt >= startOfToday.getTime()).length;
    const unread = messages.filter((m) => m.readStatus !== "read").length;
    return {
      totalDevices: devices.length,
      onlineDevices: online,
      offlineDevices: Math.max(0, devices.length - online),
      totalMessages: messages.length,
      todayMessages: today,
      unreadMessages: unread,
    };
  }, [devices, messages]);

  const filteredMessages = useMemo(() => {
    const startOfToday = new Date();
    startOfToday.setHours(0, 0, 0, 0);
    const sevenDaysAgo = Date.now() - 7 * 24 * 60 * 60 * 1000;
    const q = search.trim().toLowerCase();

    return messages.filter((m) => {
      const okDevice = deviceFilter === "all" || m.deviceId === deviceFilter;
      const okDate =
        dateFilter === "all"
          ? true
          : dateFilter === "today"
          ? m.receivedAt >= startOfToday.getTime()
          : m.receivedAt >= sevenDaysAgo;
      const okSearch =
        !q ||
        m.sender.toLowerCase().includes(q) ||
        m.body.toLowerCase().includes(q);
      return okDevice && okDate && okSearch;
    });
  }, [messages, search, deviceFilter, dateFilter]);

  const totalPages = Math.max(1, Math.ceil(filteredMessages.length / PAGE_SIZE));
  const safePage = Math.min(page, totalPages - 1);
  const pageItems = filteredMessages.slice(safePage * PAGE_SIZE, (safePage + 1) * PAGE_SIZE);

  async function handleLogin() {
    setAuthError(null);
    try {
      await signInWithPopup(auth, googleProvider);
    } catch (e: unknown) {
      setAuthError(e instanceof Error ? e.message : "Sign-in failed");
    }
  }

  async function toggleRevoke(device: DeviceRecord) {
    await updateDoc(doc(db, "devices", device.deviceId), {
      revoked: !device.revoked,
      syncEnabled: device.revoked,
      updatedAt: serverTimestamp(),
    });
  }

  async function toggleRead(msg: SyncedMessage) {
    await updateDoc(doc(db, "messages", msg.messageId), {
      readStatus: msg.readStatus === "read" ? "unread" : "read",
    });
    setActiveMessage(null);
  }

  async function handleDelete(messageId: string) {
    await deleteDoc(doc(db, "messages", messageId));
    setActiveMessage(null);
  }

  if (authLoading) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-slateBg text-slate-300">
        {isRtl ? "جارٍ التحميل..." : "Chargement..."}
      </div>
    );
  }

  if (!user || !isVerifiedAdmin) {
    return (
      <div className="min-h-screen flex items-center justify-center p-6 bg-slateBg">
        <div className="w-full max-w-md rounded-3xl border border-slate-800 bg-slatePanel p-8 shadow-2xl space-y-6 text-center">
          <div className="mx-auto w-14 h-14 rounded-2xl bg-cyan-500/15 border border-cyan-500/30 flex items-center justify-center text-cyan-400">
            <ShieldCheck className="w-7 h-7" />
          </div>
          <div>
            <h1 className="text-2xl font-bold text-white">SMS Sync Admin</h1>
            <p className="mt-2 text-sm text-slate-400">
              {isRtl
                ? "لوحة التحكم محمية ومخصصة حصريًا لحساب المسؤول المعتمد."
                : "Tableau de bord réservé exclusivement au compte administrateur autorisé."}
            </p>
          </div>
          {!isFirebaseConfigured && (
            <div className="rounded-xl bg-amber-500/10 border border-amber-500/30 p-3 text-xs text-amber-300">
              {isRtl
                ? "قم بإضافة متغيرات VITE_FIREBASE_* في ملف .env قبل النشر."
                : "Configurez les variables VITE_FIREBASE_* dans .env."}
            </div>
          )}
          {user && !isVerifiedAdmin && (
            <div className="rounded-xl bg-rose-500/10 border border-rose-500/30 p-3 text-xs text-rose-300 space-y-2">
              <p>
                {isRtl
                  ? `الحساب الحالي (${user.email}) لا يملك صلاحية الإدارة.`
                  : `Le compte (${user.email}) n'est pas autorisé.`}
              </p>
              <button
                onClick={() => signOut(auth)}
                className="underline font-semibold"
              >
                {isRtl ? "تسجيل الخروج" : "Se déconnecter"}
              </button>
            </div>
          )}
          {authError && (
            <p className="text-xs text-rose-400">{authError}</p>
          )}
          <button
            onClick={handleLogin}
            className="w-full py-3 rounded-xl bg-cyan-500 hover:bg-cyan-400 text-slate-950 font-bold transition"
          >
            {isRtl ? "تسجيل الدخول عبر Google" : "Connexion avec Google"}
          </button>
          <button
            onClick={() => setLang(lang === "ar" ? "fr" : "ar")}
            className="text-xs text-slate-400 hover:text-cyan-400"
          >
            {lang === "ar" ? "Français" : "العربية"}
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="min-h-screen flex bg-slateBg text-slate-100">
      {/* Sidebar */}
      <aside className="w-64 shrink-0 border-e border-slate-800 bg-slatePanel p-5 flex flex-col justify-between">
        <div className="space-y-6">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-cyan-500/15 text-cyan-400 flex items-center justify-center">
              <RefreshCw className="w-5 h-5" />
            </div>
            <div>
              <h1 className="font-bold text-lg leading-tight">SMS Sync</h1>
              <p className="text-[11px] text-emerald-400 font-mono">ADMIN PANEL</p>
            </div>
          </div>

          <nav className="space-y-1.5">
            <SidebarBtn
              active={route === "overview"}
              onClick={() => setRoute("overview")}
              icon={<LayoutDashboard className="w-4 h-4" />}
              label={isRtl ? "نظرة عامة" : "Vue d'ensemble"}
            />
            <SidebarBtn
              active={route === "messages"}
              onClick={() => setRoute("messages")}
              icon={<MessageSquareText className="w-4 h-4" />}
              label={isRtl ? "إدارة الرسائل" : "Messages SMS"}
            />
            <SidebarBtn
              active={route === "devices"}
              onClick={() => setRoute("devices")}
              icon={<Smartphone className="w-4 h-4" />}
              label={isRtl ? "إدارة الأجهزة" : "Appareils"}
            />
          </nav>
        </div>

        <div className="space-y-3 border-t border-slate-800 pt-4">
          <p className="text-xs text-slate-400 truncate font-mono">{user.email}</p>
          <div className="flex gap-2">
            <button
              onClick={() => setLang(lang === "ar" ? "fr" : "ar")}
              className="flex-1 py-2 rounded-lg border border-slate-700 text-xs hover:bg-slate-800"
            >
              {lang === "ar" ? "Français" : "العربية"}
            </button>
            <button
              onClick={() => signOut(auth)}
              className="px-3 py-2 rounded-lg border border-rose-500/40 text-rose-400 hover:bg-rose-500/10"
              aria-label="Logout"
            >
              <LogOut className="w-4 h-4" />
            </button>
          </div>
        </div>
      </aside>

      {/* Main Content */}
      <main className="flex-1 p-6 md:p-8 overflow-y-auto space-y-6">
        {dataError && (
          <div className="rounded-xl bg-rose-500/10 border border-rose-500/40 p-4 text-sm text-rose-300">
            {dataError}
          </div>
        )}

        {route === "overview" && (
          <>
            <h2 className="text-2xl font-bold">
              {isRtl ? "نظرة عامة على لوحة التحكم" : "Vue d'ensemble"}
            </h2>
            <div className="grid grid-cols-2 lg:grid-cols-3 gap-4">
              <StatCard label={isRtl ? "إجمالي الأجهزة" : "Total appareils"} value={stats.totalDevices} />
              <StatCard label={isRtl ? "إجمالي الرسائل" : "Total SMS"} value={stats.totalMessages} />
              <StatCard label={isRtl ? "رسائل اليوم" : "Reçus aujourd'hui"} value={stats.todayMessages} />
              <StatCard label={isRtl ? "أجهزة متصلة" : "En ligne"} value={stats.onlineDevices} accent="emerald" />
              <StatCard label={isRtl ? "أجهزة غير متصلة" : "Hors ligne"} value={stats.offlineDevices} />
              <StatCard label={isRtl ? "غير مقروءة" : "Non lus"} value={stats.unreadMessages} accent="amber" />
            </div>

            <div className="rounded-2xl border border-slate-800 bg-slatePanel p-5 space-y-4">
              <h3 className="font-semibold text-lg">
                {isRtl ? "أحدث الرسائل المتزامنة" : "Derniers SMS synchronisés"}
              </h3>
              {messages.length === 0 ? (
                <p className="text-sm text-slate-400 py-8 text-center">
                  {isRtl ? "لا توجد رسائل متزامنة بعد." : "Aucun SMS synchronisé pour le moment."}
                </p>
              ) : (
                <div className="divide-y divide-slate-800">
                  {messages.slice(0, 8).map((m) => (
                    <div
                      key={m.messageId}
                      onClick={() => setActiveMessage(m)}
                      className="py-3 flex items-center justify-between gap-4 cursor-pointer hover:bg-slateCard/40 px-2 rounded-lg"
                    >
                      <div className="min-w-0">
                        <p className="font-mono text-sm text-cyan-400">{m.sender}</p>
                        <p className="text-sm text-slate-300 truncate">{m.body}</p>
                      </div>
                      <div className="text-end shrink-0">
                        <p className="text-xs text-slate-300">{m.deviceName}</p>
                        <p className="text-[11px] font-mono text-slate-500">
                          {new Date(m.receivedAt).toLocaleString()}
                        </p>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </>
        )}

        {route === "messages" && (
          <div className="space-y-4">
            <h2 className="text-2xl font-bold">
              {isRtl ? "إدارة رسائل SMS" : "Gestion des SMS"}
            </h2>
            <div className="flex flex-wrap gap-3">
              <div className="relative flex-1 min-w-[220px]">
                <Search className="w-4 h-4 text-slate-400 absolute top-3 start-3" />
                <input
                  value={search}
                  onChange={(e) => {
                    setSearch(e.target.value);
                    setPage(0);
                  }}
                  placeholder={isRtl ? "بحث بالمرسل أو المحتوى..." : "Rechercher..."}
                  className="w-full ps-10 pe-4 py-2.5 rounded-xl bg-slatePanel border border-slate-700 text-sm focus:outline-none focus:border-cyan-500"
                />
              </div>
              <select
                value={deviceFilter}
                onChange={(e) => {
                  setDeviceFilter(e.target.value);
                  setPage(0);
                }}
                className="px-4 py-2.5 rounded-xl bg-slatePanel border border-slate-700 text-sm"
              >
                <option value="all">{isRtl ? "جميع الأجهزة" : "Tous les appareils"}</option>
                {devices.map((d) => (
                  <option key={d.deviceId} value={d.deviceId}>
                    {d.deviceName}
                  </option>
                ))}
              </select>
              <select
                value={dateFilter}
                onChange={(e) => {
                  setDateFilter(e.target.value as "all" | "today" | "7d");
                  setPage(0);
                }}
                className="px-4 py-2.5 rounded-xl bg-slatePanel border border-slate-700 text-sm"
              >
                <option value="all">{isRtl ? "كل التواريخ" : "Toutes les dates"}</option>
                <option value="today">{isRtl ? "اليوم" : "Aujourd'hui"}</option>
                <option value="7d">{isRtl ? "آخر 7 أيام" : "7 derniers jours"}</option>
              </select>
            </div>

            <div className="rounded-2xl border border-slate-800 bg-slatePanel overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slateCard text-slate-400 text-xs">
                  <tr>
                    <th className="p-3 text-start">{isRtl ? "المرسل" : "Expéditeur"}</th>
                    <th className="p-3 text-start">{isRtl ? "الرسالة" : "Contenu"}</th>
                    <th className="p-3 text-start">{isRtl ? "الجهاز" : "Appareil"}</th>
                    <th className="p-3 text-start">{isRtl ? "التاريخ والوقت" : "Date & Heure"}</th>
                    <th className="p-3 text-start">{isRtl ? "الحالة" : "Statut"}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800">
                  {pageItems.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="p-8 text-center text-slate-400">
                        {isRtl ? "لا توجد رسائل مطابقة." : "Aucun message correspondant."}
                      </td>
                    </tr>
                  ) : (
                    pageItems.map((m) => (
                      <tr
                        key={m.messageId}
                        onClick={() => setActiveMessage(m)}
                        className="hover:bg-slateCard/40 cursor-pointer"
                      >
                        <td className="p-3 font-mono text-cyan-400 whitespace-nowrap">{m.sender}</td>
                        <td className="p-3 max-w-md truncate">{m.body}</td>
                        <td className="p-3 whitespace-nowrap">{m.deviceName}</td>
                        <td className="p-3 font-mono text-xs text-slate-400 whitespace-nowrap">
                          {new Date(m.receivedAt).toLocaleString()}
                        </td>
                        <td className="p-3 whitespace-nowrap">
                          <span
                            className={`px-2.5 py-1 rounded-full text-xs ${
                              m.readStatus === "read"
                                ? "bg-slate-800 text-slate-300"
                                : "bg-cyan-500/15 text-cyan-300"
                            }`}
                          >
                            {m.readStatus === "read"
                              ? isRtl ? "مقروءة" : "Lu"
                              : isRtl ? "جديدة" : "Non lu"}
                          </span>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>

            <div className="flex items-center justify-between text-sm">
              <button
                disabled={safePage === 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="px-4 py-2 rounded-xl border border-slate-700 disabled:opacity-40 flex items-center gap-1"
              >
                <ChevronRight className="w-4 h-4" />
                {isRtl ? "السابق" : "Précédent"}
              </button>
              <span className="text-slate-400 font-mono">
                {safePage + 1} / {totalPages}
              </span>
              <button
                disabled={safePage >= totalPages - 1}
                onClick={() => setPage((p) => Math.min(totalPages - 1, p + 1))}
                className="px-4 py-2 rounded-xl border border-slate-700 disabled:opacity-40 flex items-center gap-1"
              >
                {isRtl ? "التالي" : "Suivant"}
                <ChevronLeft className="w-4 h-4" />
              </button>
            </div>
          </div>
        )}

        {route === "devices" && (
          <div className="space-y-4">
            <h2 className="text-2xl font-bold">
              {isRtl ? "إدارة الأجهزة المتصلة" : "Appareils connectés"}
            </h2>
            {devices.length === 0 ? (
              <div className="rounded-2xl border border-slate-800 bg-slatePanel p-12 text-center text-slate-400">
                {isRtl ? "لا توجد أجهزة مسجّلة حتى الآن." : "Aucun appareil enregistré."}
              </div>
            ) : (
              <div className="grid md:grid-cols-2 gap-4">
                {devices.map((dev) => {
                  const lastMillis = dev.lastSeen?.toMillis?.() ?? 0;
                  const online = !dev.revoked && Date.now() - lastMillis < ONLINE_THRESHOLD_MS;
                  return (
                    <div
                      key={dev.deviceId}
                      className="rounded-2xl border border-slate-800 bg-slatePanel p-5 space-y-4"
                    >
                      <div className="flex items-start justify-between">
                        <div>
                          <h3 className="font-bold text-lg">{dev.deviceName}</h3>
                          <p className="text-xs font-mono text-slate-400">{dev.deviceId}</p>
                        </div>
                        <span
                          className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs ${
                            dev.revoked
                              ? "bg-rose-500/15 text-rose-300"
                              : online
                              ? "bg-emerald-500/15 text-emerald-300"
                              : "bg-slate-800 text-slate-300"
                          }`}
                        >
                          {online ? <Wifi className="w-3.5 h-3.5" /> : <WifiOff className="w-3.5 h-3.5" />}
                          {dev.revoked
                            ? isRtl ? "ملغى" : "Révoqué"
                            : online
                            ? isRtl ? "متصل" : "En ligne"
                            : isRtl ? "غير متصل" : "Hors ligne"}
                        </span>
                      </div>
                      <div className="text-xs text-slate-400 space-y-1">
                        <p>{isRtl ? "الحساب:" : "Compte :"} <span className="text-slate-200">{dev.userEmail}</span></p>
                        <p>{isRtl ? "آخر مزامنة:" : "Dernière synchro :"} <span className="font-mono text-slate-200">{lastMillis ? new Date(lastMillis).toLocaleString() : "—"}</span></p>
                        <p>{isRtl ? "الرسائل المتزامنة:" : "Messages :"} <span className="font-mono text-cyan-400">{dev.messageCount}</span></p>
                      </div>
                      <button
                        onClick={() => toggleRevoke(dev)}
                        className={`w-full py-2.5 rounded-xl text-xs font-bold transition ${
                          dev.revoked
                            ? "bg-emerald-500 hover:bg-emerald-400 text-slate-950"
                            : "bg-rose-500/15 border border-rose-500/40 text-rose-300 hover:bg-rose-500/25"
                        }`}
                      >
                        {dev.revoked
                          ? isRtl ? "إعادة تفعيل المزامنة" : "Réactiver la synchro"
                          : isRtl ? "تعطيل وإلغاء صلاحية الجهاز" : "Révoquer l'accès"}
                      </button>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        )}
      </main>

      {/* Message Detail Modal */}
      {activeMessage && (
        <div className="fixed inset-0 bg-black/70 flex items-center justify-center p-4 z-50">
          <div className="w-full max-w-lg rounded-2xl border border-slate-700 bg-slatePanel p-6 space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="font-bold text-lg">{isRtl ? "تفاصيل الرسالة" : "Détails du message"}</h3>
              <button onClick={() => setActiveMessage(null)} className="p-1 text-slate-400 hover:text-white">
                <X className="w-5 h-5" />
              </button>
            </div>
            <div className="text-xs text-slate-400 space-y-1 font-mono">
              <p>{activeMessage.sender}</p>
              <p>{activeMessage.deviceName} • {new Date(activeMessage.receivedAt).toLocaleString()}</p>
            </div>
            <div className="rounded-xl bg-slateCard p-4 text-sm leading-relaxed whitespace-pre-wrap">
              {activeMessage.body}
            </div>
            <div className="flex gap-3">
              <button
                onClick={() => toggleRead(activeMessage)}
                className="flex-1 py-2.5 rounded-xl bg-cyan-500 text-slate-950 font-bold text-xs flex items-center justify-center gap-1.5"
              >
                <CheckCheck className="w-4 h-4" />
                {activeMessage.readStatus === "read"
                  ? isRtl ? "تحديد كغير مقروءة" : "Marquer non lu"
                  : isRtl ? "تحديد كمقروءة" : "Marquer lu"}
              </button>
              <button
                onClick={() => handleDelete(activeMessage.messageId)}
                className="flex-1 py-2.5 rounded-xl bg-rose-500/15 border border-rose-500/40 text-rose-300 font-bold text-xs flex items-center justify-center gap-1.5"
              >
                <Trash2 className="w-4 h-4" />
                {isRtl ? "حذف الرسالة" : "Supprimer"}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

function SidebarBtn({
  active,
  onClick,
  icon,
  label,
}: {
  active: boolean;
  onClick: () => void;
  icon: React.ReactNode;
  label: string;
}) {
  return (
    <button
      onClick={onClick}
      className={`w-full flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm font-semibold transition ${
        active
          ? "bg-cyan-500/15 text-cyan-300 border border-cyan-500/30"
          : "text-slate-400 hover:bg-slate-800/60 hover:text-slate-100"
      }`}
    >
      {icon}
      {label}
    </button>
  );
}

function StatCard({
  label,
  value,
  accent,
}: {
  label: string;
  value: number;
  accent?: "emerald" | "amber";
}) {
  const color =
    accent === "emerald"
      ? "text-emerald-400"
      : accent === "amber"
      ? "text-amber-400"
      : "text-white";
  return (
    <div className="rounded-2xl border border-slate-800 bg-slatePanel p-5 space-y-2">
      <p className={`text-3xl font-bold font-mono ${color}`}>{value}</p>
      <p className="text-xs text-slate-400">{label}</p>
    </div>
  );
}
