// 동의 메일의 버튼(/g/m/{token}): 동의하기, 동의하지 않기, 동의한 내용 보기, 취소하기. 취소하면 자녀의 계정, 기록, 파일을 바로 지워요.
import { ApiError, publicHandler, sqlError } from "../_shared/http.ts";
import { GUARDIAN_ERRORS } from "../_shared/guardian.ts";
import { emptyFolder, removeInviteCards } from "../_shared/storage.ts";

Deno.serve(publicHandler("guardian-manage", async (admin, body) => {
  const token = String(body.token ?? "");
  if (!/^[0-9a-f]{32}$/.test(token)) throw new ApiError("GUARDIAN_CLOSED", 410);

  if (body.action === "agree" || body.action === "refuse") {
    const { data, error } = await admin.rpc("guardian_decide", { p_token: token, p_agree: body.action === "agree" });
    sqlError(error, GUARDIAN_ERRORS);
    return { status: data };
  }
  if (body.action !== "cancel") {
    const { data, error } = await admin.rpc("guardian_view", { p_token: token });
    if (error) throw error;
    if (!data) throw new ApiError("GUARDIAN_CLOSED", 410);
    return data;
  }

  const { data: child, error } = await admin.rpc("guardian_cancel", { p_token: token });
  sqlError(error, GUARDIAN_ERRORS);
  if (child) {
    const { error: deleteError } = await admin.rpc("account_delete", { p_user: child });
    if (deleteError) throw deleteError;
    await emptyFolder(admin, "backups", child);
    await emptyFolder(admin, "exports", child);
    await removeInviteCards(admin, child);
    // 직접 탈퇴할 때와 달리 30일을 기다리지 않아요.
    const { data: purged, error: purgeError } = await admin.rpc("purge_account", {
      p_user: child, p_now: new Date(Date.now() + 31 * 24 * 3600_000).toISOString(),
    });
    if (purgeError) throw purgeError;
    // 로그인만 하고 가입은 끝내지 않은 계정이에요.
    if (!purged) await admin.auth.admin.deleteUser(child);
  }
  return { status: "canceled" };
}));
