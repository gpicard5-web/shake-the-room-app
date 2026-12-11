#!/usr/bin/env node
// Sends a test "new show" alert to every phone with alerts turned on.
// Run from GitHub: Actions > "Send a test alert" > Run workflow.
import { sendTopicNotification } from './fcm.mjs';

if (!process.env.FIREBASE_SERVICE_ACCOUNT) {
  console.error('FIREBASE_SERVICE_ACCOUNT secret is missing.');
  process.exit(1);
}
const result = await sendTopicNotification({
  serviceAccount: JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT),
  topic: 'new-shows',
  title: 'Shake The Room test alert 🤘',
  body: process.env.MESSAGE || 'Alerts are working! You\'ll hear from us when new shows are announced.',
});
console.log('Sent:', result.name);
