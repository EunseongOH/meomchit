// 구매 확인. 앱은 이 함수가 성공한 뒤에야 플러스를 켜고 acknowledge를 불러요. 개발 스펙 7.1, 8.4.
import { ApiError, handler, sqlError } from "../_shared/http.ts";
import { fetchSubscription } from "../_shared/play.ts";

Deno.serve(handler("billing-verify", async ({ userId, admin, body }) => {
  const token = String(body.purchase_token ?? "");
  const productId = String(body.product_id ?? "");
  if (!token || !productId) throw new ApiError("BAD_REQUEST", 400);
  const sub = await fetchSubscription(token);
  if (!sub || sub.productId !== productId) throw new ApiError("PURCHASE_INVALID", 422);
  const { data, error } = await admin.rpc("apply_subscription", {
    p_user: userId, p_token: token, p_product: sub.productId, p_status: sub.status, p_expires: sub.expiresAt, p_in_trial: sub.inTrial,
  });
  sqlError(error, { PURCHASE_INVALID: 422 });
  return { status: sub.status, expires_at: sub.expiresAt, in_trial: sub.inTrial, entitlements: data };
}, { limit: [120, 3600] }));
