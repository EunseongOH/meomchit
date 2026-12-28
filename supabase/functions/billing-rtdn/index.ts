// Play 실시간 개발자 알림(RTDN)을 Pub/Sub 푸시로 받아요. 갱신, 해지, 유예, 보류, 만료를 반영해요. 개발 스펙 7.1, 8.4.
// Pub/Sub 푸시 주소에 ?secret=RTDN_SECRET 을 붙여 두고 여기서 확인해요.
import { adminClient, sameSecret } from "../_shared/http.ts";
import { fetchSubscription } from "../_shared/play.ts";

type Push = { message?: { data?: string } };
type Rtdn = { subscriptionNotification?: { purchaseToken: string; subscriptionId: string; notificationType: number }; testNotification?: unknown };

Deno.serve(async (req) => {
  const secret = Deno.env.get("RTDN_SECRET");
  if (!secret || !(await sameSecret(new URL(req.url).searchParams.get("secret") ?? "", secret))) return new Response("unauthorized", { status: 401 });
  try {
    const push = await req.json() as Push;
    const decoded = JSON.parse(atob(push.message?.data ?? "")) as Rtdn;
    const n = decoded.subscriptionNotification;
    if (!n) return new Response("ok"); // 테스트 알림
    const admin = adminClient();
    const { data: known } = await admin.from("subscriptions").select("user_id").eq("purchase_token", n.purchaseToken).maybeSingle();
    // 아직 앱이 billing-verify를 부르지 않은 구매는 사용자를 몰라서 건너뛰어요. 앱이 확인할 때 반영돼요.
    if (!known) return new Response("ok");
    const sub = await fetchSubscription(n.purchaseToken);
    if (!sub) return new Response("ok");
    const { error } = await admin.rpc("apply_subscription", {
      p_user: null, p_token: n.purchaseToken, p_product: sub.productId, p_status: sub.status, p_expires: sub.expiresAt, p_in_trial: sub.inTrial,
    });
    if (error) throw error;
    console.log("rtdn", { type: n.notificationType, status: sub.status });
    return new Response("ok");
  } catch (e) {
    console.error("rtdn", e instanceof Error ? e.message : "unknown");
    // 500을 돌려주면 Pub/Sub이 다시 보내요.
    return new Response("error", { status: 500 });
  }
});
