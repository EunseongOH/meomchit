import { ApiError } from "./http.ts";

/** 하루 시작 시간(분). 자정부터 오전 6시까지 30분 단위예요. */
export function dayStartMin(value: unknown): number {
  const m = Number(value);
  if (!Number.isInteger(m) || m < 0 || m > 6 * 60 || m % 30 !== 0) throw new ApiError("BAD_REQUEST", 400, { field: "day_start_min" });
  return m;
}
