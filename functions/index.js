/**
 * TCL Voice Bridge: despierta el televisor con un push FCM cuando llega un comando.
 *
 * Por qué existe: en TVs TCL con poca RAM, el optimizador TGuard cierra la app mientras
 * YouTube/Netflix están abiertos, así que la app no puede quedarse escuchando Firestore.
 * Google Play services (que TCL nunca cierra) entrega este push y Android levanta la app,
 * que procesa los comandos PENDING en ~1-3 s.
 */
const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { logger } = require("firebase-functions");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();

// Base de datos Firestore con nombre que usa la app (R.string.firestore_database_id).
const DATABASE_ID = "ai-studio-android-tclvoice-ced3868a-74a3-43e1-9a41-91e02aae9649";

// Debe coincidir con la ubicación de esa base de datos (Google Cloud → Firestore → Ubicación).
const REGION = "us-east1";

const db = getFirestore(DATABASE_ID);

const STALE_TOKEN_ERRORS = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token",
]);

exports.wakeTvOnCommand = onDocumentCreated(
  {
    document: "users/{uid}/tv_commands/{commandId}",
    database: DATABASE_ID,
    region: REGION,
    retry: false,
  },
  async (event) => {
    const command = event.data?.data();
    if (!command || command.status !== "PENDING") return;

    const { uid, commandId } = event.params;
    const devices = await db
      .collection(`users/${uid}/tv_devices`)
      .where("deviceRole", "==", "TV_RECEIVER")
      .get();

    const targets = devices.docs
      .map((doc) => ({ ref: doc.ref, token: doc.get("fcmToken") }))
      .filter((t) => typeof t.token === "string" && t.token.length > 0);

    if (targets.length === 0) {
      logger.info("Sin TVs con token FCM registrado", { uid, commandId });
      return;
    }

    const response = await getMessaging().sendEachForMulticast({
      tokens: targets.map((t) => t.token),
      // Solo datos (sin notificación visible): la app decide qué hacer.
      data: { type: "tv_command", commandId },
      android: {
        priority: "high",
        ttl: 60 * 1000, // un comando de voz viejo ya no sirve
      },
    });

    // Limpiar tokens de apps desinstaladas o reinstaladas.
    const cleanups = [];
    response.responses.forEach((result, i) => {
      const code = result.error?.code;
      if (code && STALE_TOKEN_ERRORS.has(code)) {
        cleanups.push(targets[i].ref.update({ fcmToken: FieldValue.delete() }));
      } else if (code) {
        logger.warn("Fallo al enviar push", { uid, commandId, code });
      }
    });
    await Promise.all(cleanups);

    logger.info(`Push enviado a ${response.successCount}/${targets.length} TV(s)`, {
      uid,
      commandId,
    });
  }
);
