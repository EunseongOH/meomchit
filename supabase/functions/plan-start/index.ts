// 출시 기념 무료 공개: 결제 없이 요금제를 시작해요. 무료 공개가 끝났으면 OFFER_CLOSED예요.
import { ApiError, handler, sqlError } from "../_shared/http.ts";

Deno.serve(handler("plan-start", async ({ userId, admin, body }) => {
  const productId = String(body.product_id ?? "");
  if (!productId) throw new ApiError("BAD_REQUEST", 400, { field: "product_id" });
  const { data, error } = await admin.rpc("start_open_plan", { p_user: userId, p_product: productId });
  sqlError(error, { OFFER_CLOSED: 410, PROFILE_REQUIRED: 409 });
  return { entitlements: data };
}, { limit: [30, 3600] }));
