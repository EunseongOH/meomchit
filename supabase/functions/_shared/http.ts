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
  | "REVIEW_LOGIN_INVALID"
  | "INVITE_EXPIRED"
  | "INVITE_TAKEN"
  | "INVITE_SELF"
  | "INVITE_BLOCKED"
  | "INVITE_CANCELED"
  | "FRIEND_REQUIRED"
  | "CHEER_LIMIT"
  | "GOAL_REQUIRED"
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
  | "OFFER_CLOSED"
  | "CHALLENGE_ACTIVE"
  | "RATE_LIMITED"
  | "TOO_LARGE"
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
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });

export type Ctx = {
  userId: string;
  token: string; // 이 요청의 로그인 토큰. 세션을 끝낼 때만 써요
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

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export const isUuid = (v: unknown): v is string => typeof v === "string" && UUID.test(v);

const hex = (b: ArrayBuffer) => [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
export const sha256 = async (s: string) => hex(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s)));
/** 이메일과 접속 주소는 횟수만 세면 돼서, 되돌릴 수 없는 값으로 바꿔 둬요. */
export const peppered = (s: string) => sha256(`${Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")}:${s}`);

/** 비밀 값 비교. 해시끼리 비교해서, 걸린 시간으로 앞 글자부터 맞춰 볼 수 없어요. */
export const sameSecret = async (a: string, b: string) => (await sha256(a)) === (await sha256(b));

/** 접속 주소. x-forwarded-for의 앞쪽 값은 부르는 쪽이 지어낼 수 있어서 Cloudflare가 적은 값을 먼저 써요. */
export const clientIp = (req: Request) =>
  req.headers.get("cf-connecting-ip") ?? (req.headers.get("x-forwarded-for") ?? "").split(",")[0].trim();

const MAX_BODY = 1_000_000; // 가장 큰 요청은 초대 카드(약 400KB)예요

/** JSON 본문을 읽어요. 객체가 아니면 빈 객체로 봐요. */
async function readBody(req: Request): Promise<Record<string, unknown>> {
  if (req.method === "GET" || !req.body) return {};
  const chunks: Uint8Array[] = [];
  let size = 0;
  for await (const chunk of req.body) {
    size += chunk.length;
    if (size > MAX_BODY) throw new ApiError("TOO_LARGE", 413);
    chunks.push(chunk);
  }
  try {
    const body = JSON.parse(await new Blob(chunks as BlobPart[]).text());
    return body && typeof body === "object" && !Array.isArray(body) ? body : {};
  } catch {
    return {};
  }
}

/** [횟수, 초]. 이 시간 안에 이 횟수까지만 받아요. */
export type Limit = [max: number, seconds: number];
const DEFAULT_LIMIT: Limit = [120, 60];

/** 너무 자주 부르면 RATE_LIMITED. 횟수를 세지 못했을 때는 막지 않아요(서비스가 멈추지 않게). */
export async function rateLimit(admin: SupabaseClient, key: string, [max, seconds]: Limit) {
  const { data, error } = await admin.rpc("rate_hit", { p_key: key, p_max: max, p_window_sec: seconds });
  if (error) console.error("rate_hit", error.message);
  if (data === false) throw new ApiError("RATE_LIMITED", 429);
}

/**
 * 로그인 전에 부르는 함수(auth-naver, 보호자 동의)용. 사용자 인증은 없고 오류 형식만 같아요.
 * 세션을 새로 만드는 일이라 요청 id로 저장한 응답을 되돌려주지 않아요(토큰이 저장되면 안 돼서).
 */
export function publicHandler(fn: string, run: (admin: SupabaseClient, body: Record<string, unknown>, req: Request) => Promise<unknown>) {
  return async (req: Request): Promise<Response> => {
    try {
      const body = await readBody(req);
      return json((await run(adminClient(), body, req)) ?? {});
    } catch (e) {
      return errorResponse(fn, e);
    }
  };
}

type Options = {
  limit?: Limit;
  /** false면 응답을 저장하지 않아요. 파일을 받을 수 있는 서명 URL이 DB에 남지 않게 해요. */
  store?: boolean;
};

/** 인증된 요청만 받고, 같은 사람이 같은 x-request-id로 다시 부르면 저장된 응답을 그대로 돌려줘요. */
export function handler(fn: string, run: (ctx: Ctx) => Promise<unknown>, { limit = DEFAULT_LIMIT, store = true }: Options = {}) {
  return async (req: Request): Promise<Response> => {
    try {
      const admin = adminClient();
      const token = req.headers.get("authorization")?.replace(/^Bearer /, "");
      if (!token) throw new ApiError("UNAUTHENTICATED", 401);
      const { data: auth, error: authError } = await admin.auth.getUser(token);
      if (authError || !auth.user) throw new ApiError("UNAUTHENTICATED", 401);
      const userId = auth.user.id;

      await rateLimit(admin, `${fn}:${userId}`, limit);

      const id = req.headers.get("x-request-id");
      const requestId = store && isUuid(id) ? id : null;
      if (requestId) {
        const { data: done } = await admin
          .from("processed_requests")
          .select("response")
          .eq("request_id", requestId)
          .eq("user_id", userId) // 남의 요청 id를 알아도 그 응답은 볼 수 없어요
          .eq("fn", fn)
          .maybeSingle();
        if (done) return json(done.response);
      }

      const body = await readBody(req);
      const result = (await run({ userId, token, admin, body })) ?? {};

      if (requestId) {
        await admin.from("processed_requests").upsert({
          request_id: requestId,
          user_id: userId,
          fn,
          response: result,
        }, { onConflict: "request_id", ignoreDuplicates: true });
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
