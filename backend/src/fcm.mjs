// Sends push notifications through Firebase Cloud Messaging (HTTP v1 API).
// Firebase relays them to Apple's push service, so we don't need to store
// any device tokens: every app install subscribes to the "new-shows" topic.
//
// Needs one secret: FIREBASE_SERVICE_ACCOUNT, the JSON key of a Firebase
// service account (Firebase console > Project settings > Service accounts).

import { createSign } from 'node:crypto';

const b64url = (buf) => Buffer.from(buf).toString('base64url');

async function accessToken(serviceAccount) {
  const now = Math.floor(Date.now() / 1000);
  const header = b64url(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const claims = b64url(JSON.stringify({
    iss: serviceAccount.client_email,
    scope: 'https://www.googleapis.com/auth/firebase.messaging',
    aud: 'https://oauth2.googleapis.com/token',
    iat: now,
    exp: now + 3600,
  }));
  const signer = createSign('RSA-SHA256');
  signer.update(`${header}.${claims}`);
  const jwt = `${header}.${claims}.${b64url(signer.sign(serviceAccount.private_key))}`;

  const res = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
      assertion: jwt,
    }),
  });
  if (!res.ok) throw new Error(`Google auth failed: ${res.status} ${await res.text()}`);
  return (await res.json()).access_token;
}

export async function sendTopicNotification({ serviceAccount, topic, title, body, data = {} }) {
  const token = await accessToken(serviceAccount);
  const res = await fetch(
    `https://fcm.googleapis.com/v1/projects/${serviceAccount.project_id}/messages:send`,
    {
      method: 'POST',
      headers: { authorization: `Bearer ${token}`, 'content-type': 'application/json' },
      body: JSON.stringify({
        message: {
          topic,
          notification: { title, body },
          data,
          apns: { payload: { aps: { sound: 'default' } } },
        },
      }),
    },
  );
  if (!res.ok) throw new Error(`FCM send failed: ${res.status} ${await res.text()}`);
  return res.json();
}
