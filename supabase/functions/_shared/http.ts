// 모든 Edge Function이 같이 쓰는 처리: 인증, 요청 id 중복 방지, 오류 형식, 기능 권한 검사.
// 개발 스펙 7장, 8.7, 10장 기준.
import { createClient, SupabaseClient } from "jsr:@supabase/supabase-js@2";

export type ErrorCode =
  | "UNAUTHENTICATED"
  | "BAD_REQUEST"
  | "FEATURE_LOCKED"
  | "NICKNAME_TAKEN"
  | "NICKNAME_INVALID"
  | "CONSENT_REQUIRED"
  | "PROFILE_REQUIRED"
  | "NOT_RECORD_DEVICE"
  | "NO_BACKUP"
  | "EXPORT_COOLDOWN"
  | "NO_EXPORT"
  | "CONFIRM_MISMATCH"
  | "NAVER_TOKEN_INVALID"
  | "INVITE_EXPIRED"
  | "INVITE_TAKEN"
  | "INVITE_SELF"
  | "INVITE_BLOCKED"
  | "INVITE_CANCELED"
  | "FRIEND_REQUIRED"
  | "CHEER_LIMIT"
  | "GOAL_REQUIRED"
  | "APP_IN_OTHER_CHALLENGE"
  | "TOO_MANY_CHALLENGES"
  | "CHALLENGE_EXPIRED"
  | "ALREADY_STARTED"
  | "NOT_ENOUGH_MEMBERS"
  | "DAY_OUT_OF_RANGE"
  | "GROUP_FULL"
  | "APP_MUST_MATCH"
  | "BLOCKED_MEMBER"
  | "GUARDIAN_REQUIRED"
  | "GUARDIAN_NOT_READY"
  | "GUARDIAN_CANNOT_ASK"
  | "GUARDIAN_CLOSED"
  | "MAIL_LIMIT"
  | "MAIL_BUSY"
  | "MAIL_FAILED"
  | "REQUEST_PENDING"
  | "REQUEST_COOLDOWN"
  | "REQUEST_CLOSED"
  | "PURCHASE_INVALID"
  | "CHALLENGE_ACTIVE"
  | "INTERNAL";

export class ApiError extends Error {
  constructor(
    public code: ErrorCode | string,
    public status: number,
    public extra: Record<string, unknown> = {},
  ) {
    super(code);
  }
}

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8" },
  });

export type Ctx = {
  userId: string;
  admin: SupabaseClient; // service role: 쓰기는 이것으로만
  body: Record<string, unknown>;
};

export function adminClient(): SupabaseClient {
  return createClient(
    Deno.env.get("SUPABASE_URL")!,
    Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!,
    { auth: { persistSession: false } },
  );
}

function errorResponse(fn: string, e: unknown): Response {
  if (e instanceof ApiError) {
    return json({ error: { code: e.code, ...e.extra } }, e.status);
  }
  console.error(fn, e instanceof Error ? e.message : "unknown");
  return json({ error: { code: "INTERNAL" } }, 500);
}

/**
 * 로그인 전에 부르는 함수(auth-naver, 보호자 동의)용. 사용자 인증은 없고 오류 형식만 같아요.
 * 세션을 새로 만드는 일이라 요청 id로 저장한 응답을 되돌려주지 않아요(토큰이 저장되면 안 돼서).
 */
export function publicHandler(fn: string, run: (admin: SupabaseClient, body: Record<string, unknown>, req: Request, raw: string) => Promise<unknown>) {
  return async (req: Request): Promise<Response> => {
    try {
      const raw = await req.text(); // 웹훅 서명은 받은 글자 그대로 확인해야 해요.
      let body: Record<string, unknown> = {};
      try { body = JSON.parse(raw) ?? {}; } catch { /* 빈 요청 */ }
      return json((await run(adminClient(), body, req, raw)) ?? {});
    } catch (e) {
      return errorResponse(fn, e);
    }
  };
}

/** 인증된 요청만 받고, 같은 x-request-id는 저장된 응답을 그대로 돌려줘요. */
export function handler(fn: string, run: (ctx: Ctx) => Promise<unknown>) {
  return async (req: Request): Promise<Response> => {
    try {
      const admin = adminClient();
      const token = req.headers.get("authorization")?.replace(/^Bearer /, "");
      if (!token) throw new ApiError("UNAUTHENTICATED", 401);
      const { data: auth, error: authError } = await admin.auth.getUser(token);
      if (authError || !auth.user) throw new ApiError("UNAUTHENTICATED", 401);
      const userId = auth.user.id;

      const requestId = req.headers.get("x-request-id");
      if (requestId) {
        const { data: done } = await admin
          .from("processed_requests")
          .select("response")
          .eq("request_id", requestId)
          .maybeSingle();
        if (done) return json(done.response);
      }

      const body = req.method === "GET" ? {} : await req.json().catch(() => ({}));
      const result = (await run({ userId, admin, body })) ?? {};

      if (requestId) {
        await admin.from("processed_requests").upsert({
          request_id: requestId,
          user_id: userId,
          fn,
          response: result,
        });
      }
      return json(result);
    } catch (e) {
      return errorResponse(fn, e);
    }
  };
}

/** SQL 함수가 raise exception 'CODE'로 던진 오류를 ApiError로 바꿔요. */
export function sqlError(error: { message?: string } | null, map: Record<string, number>) {
  if (!error) return;
  const code = Object.keys(map).find((k) => error.message?.includes(k));
  if (code) throw new ApiError(code, map[code]);
  throw error;
}

type Entitlements = {
  plan: string;
  features: Record<string, { enabled: boolean; limit: number | null }>;
};

/**
 * 기능 권한 검사. 요금제 이름을 보지 않고 기능 키로만 물어봐요.
 * current를 주면 한도와 비교하고, 넘으면 FEATURE_LOCKED(402)를 던져요.
 */
export async function requireFeature(
  admin: SupabaseClient,
  userId: string,
  featureKey: string,
  current?: number,
) {
  const { data, error } = await admin.rpc("entitlements_for", { p_user: userId });
  if (error) throw error;
  const f = (data as Entitlements).features[featureKey];
  // 설정에 없는 기능은 막지 않아요. 새 기능을 먼저 열어두고 나중에 유료로 옮길 수 있게.
  if (!f) return;
  const overLimit = current !== undefined && f.limit !== null && current >= f.limit;
  if (!f.enabled || overLimit) {
    throw new ApiError("FEATURE_LOCKED", 402, { feature_key: featureKey, limit: f.limit });
  }
}
