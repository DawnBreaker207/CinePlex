export interface ProblemDetail {
  status: number;
  title?: string;
  detail?: string;
  code?: string;
  reason?: string;
  requestId?: string;
  fieldErrors?: Record<string, string>;
}

export function extractProblemDetail(err: unknown): ProblemDetail {
  const e = err as {
    status?: number;
    message?: string;
    error?: {
      status?: number;
      title?: string;
      message?: string;
      detail?: string;
      code?: string;
      reason?: string;
      requestId?: string;
      errors?: Record<string, string>;
    };
  };
  const body = e?.error;
  return {
    status: body?.status ?? e?.status ?? 0,
    title: body?.title,
    detail: body?.detail ?? body?.message ?? e?.message ?? 'Unexpected error',
    code: body?.code,
    reason: body?.reason,
    requestId: body?.requestId,
    fieldErrors: body?.errors,
  };
}
