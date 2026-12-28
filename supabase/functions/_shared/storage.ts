// 계정에 딸린 Storage 파일 지우기. storage-jobs와 보호자 동의 취소가 같이 써요.
import { SupabaseClient } from "jsr:@supabase/supabase-js@2";

export const PAGE = 100;

/** 한 사용자의 폴더를 비워요. 남은 파일이 있으면 오류를 던져서 계정을 지우지 않게 해요. */
export async function emptyFolder(admin: SupabaseClient, bucket: string, folder: string) {
  for (let i = 0; i < 20; i++) {
    const { data, error } = await admin.storage.from(bucket).list(folder, { limit: PAGE });
    if (error) throw error;
    if (!data?.length) return;
    const { error: removeError } = await admin.storage.from(bucket).remove(data.map((f) => `${folder}/${f.name}`));
    if (removeError) throw removeError;
  }
  throw new Error("folder not empty");
}

/** 초대 카드는 닉네임이 들어간 공개 이미지라서, 쓸 일이 끝난 초대의 카드는 지워요. inviter를 주면 그 사람이 만든 카드를 모두 지워요. */
export async function removeInviteCards(admin: SupabaseClient, inviter?: string): Promise<number> {
  let done = 0;
  for (let i = 0; i < 20; i++) {
    const query = admin.from("invites").select("code").not("card_at", "is", null).limit(PAGE);
    const { data, error } = await (inviter
      ? query.eq("inviter", inviter)
      : query.or(`expires_at.lt.${new Date().toISOString()},canceled_at.not.is.null`));
    if (error) throw error;
    if (!data.length) return done;
    const codes = data.map((x) => x.code as string);
    const { error: removeError } = await admin.storage.from("invite-cards").remove(codes.map((c) => `${c}.jpg`));
    if (removeError) throw removeError;
    const { error: rowError } = await admin.from("invites").update({ card_at: null }).in("code", codes);
    if (rowError) throw rowError;
    done += codes.length;
  }
  return done;
}
