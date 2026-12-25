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
