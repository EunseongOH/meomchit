// Google Play Developer API로 구독 확인. 서비스 계정 키(JSON)는 비밀 값 PLAY_SERVICE_ACCOUNT에만 둬요. 개발 스펙 8.4.
import { googleAccessToken } from "./google.ts";

const PACKAGE = Deno.env.get("PLAY_PACKAGE_NAME") ?? "app.mumchit";

export type PlaySub = { productId: string; status: string; expiresAt: string | null; inTrial: boolean; acknowledged: boolean };

/** Play 구독 상태를 subscriptions.status 값으로 바꿔요. */
export function mapState(state: string): string {
  switch (state) {
    case "SUBSCRIPTION_STATE_ACTIVE": return "active";
    case "SUBSCRIPTION_STATE_IN_GRACE_PERIOD": return "grace";
    case "SUBSCRIPTION_STATE_ON_HOLD":
    case "SUBSCRIPTION_STATE_PAUSED": return "on_hold";
    case "SUBSCRIPTION_STATE_CANCELED": return "canceled"; // 만료 전까지는 쓸 수 있어요
    default: return "expired";
  }
}

export async function fetchSubscription(token: string): Promise<PlaySub | null> {
  const raw = Deno.env.get("PLAY_SERVICE_ACCOUNT");
  if (!raw) throw new Error("PLAY_SERVICE_ACCOUNT missing");
  const access = await googleAccessToken(JSON.parse(raw), "https://www.googleapis.com/auth/androidpublisher");
  const res = await fetch(
    `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${PACKAGE}/purchases/subscriptionsv2/tokens/${encodeURIComponent(token)}`,
    { headers: { authorization: `Bearer ${access}` } },
  );
  if (res.status === 404 || res.status === 400 || res.status === 410) return null;
  if (!res.ok) throw new Error(`play ${res.status}`);
  const s = await res.json() as {
    subscriptionState: string; acknowledgementState?: string;
    lineItems?: { productId: string; expiryTime?: string; offerDetails?: { offerId?: string } }[];
  };
  const item = s.lineItems?.[0];
  if (!item) return null;
  return {
    productId: item.productId,
    status: mapState(s.subscriptionState),
    expiresAt: item.expiryTime ?? null,
    // 무료 체험 혜택의 id에 trial을 넣어요(Play Console에서 혜택을 만들 때).
    inTrial: (item.offerDetails?.offerId ?? "").includes("trial"),
    acknowledged: s.acknowledgementState === "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
  };
}
