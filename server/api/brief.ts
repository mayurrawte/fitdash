import Anthropic from "@anthropic-ai/sdk";
import { GoogleAuth } from "google-auth-library";

// POST { purchaseToken, summary } -> { brief }. The app sends daily numbers only, never a name or raw records.
// Env: ANTHROPIC_API_KEY, PLAY_SERVICE_ACCOUNT (JSON key of a service account with Play Console "View financial data").

const PACKAGE = "app.fitdash";
const SYSTEM = `You write the daily brief inside fitdash, a calm health dashboard.
From the user's data, write at most three short sentences in plain English.
The first says what kind of day to have: train hard, train moderately, take it easy, or rest and sleep earlier.
The second gives the reason, naming only the one or two numbers that matter and how they compare with the user's baseline.
An optional third gives one practical tip for today.
Do not diagnose. If a number has been well outside the baseline for several days, suggest checking with a doctor.
No emoji, no headings, no lists, no greetings.`;

const anthropic = new Anthropic();
const google = new GoogleAuth({
  credentials: JSON.parse(process.env.PLAY_SERVICE_ACCOUNT ?? "{}"),
  scopes: ["https://www.googleapis.com/auth/androidpublisher"],
});

export async function POST(request: Request): Promise<Response> {
  const body = await request.json().catch(() => null);
  const token = body?.purchaseToken;
  const summary = body?.summary;
  if (typeof token !== "string" || typeof summary !== "string" || summary.length > 8000) {
    return Response.json({ error: "bad request" }, { status: 400 });
  }

  const client = await google.getClient();
  const url = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${PACKAGE}/purchases/subscriptionsv2/tokens/${encodeURIComponent(token)}`;
  const purchase = await client.request<{ subscriptionState?: string }>({ url }).catch(() => null);
  const state = purchase?.data.subscriptionState;
  if (state !== "SUBSCRIPTION_STATE_ACTIVE" && state !== "SUBSCRIPTION_STATE_IN_GRACE_PERIOD") {
    return Response.json({ error: "no active subscription" }, { status: 402 });
  }

  try {
    const message = await anthropic.messages.create({
      model: "claude-haiku-5-5",
      max_tokens: 2000,
      output_config: { effort: "low" },
      system: SYSTEM,
      messages: [{ role: "user", content: summary }],
    });
    const brief = message.content.flatMap((b) => (b.type === "text" ? [b.text] : [])).join("").trim();
    return Response.json({ brief });
  } catch (e) {
    if (e instanceof Anthropic.APIError) return Response.json({ error: "brief failed" }, { status: 502 });
    throw e;
  }
}
