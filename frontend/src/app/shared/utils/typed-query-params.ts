import { ActivatedRoute, ParamMap, Params, Router } from '@angular/router';

export interface ListQueryState<TStatus extends string = string> {
  page: number;
  size: number;
  q: string;
  status?: TStatus | '';
  sort?: string;
}

export const DEFAULT_LIST_QUERY: ListQueryState = {
  page: 0,
  size: 20,
  q: '',
  status: '',
  sort: '',
};

export function parseListQueryParams<TStatus extends string = string>(
  paramMap: ParamMap,
  defaults: Partial<ListQueryState<TStatus>> = {},
): ListQueryState<TStatus> {
  const rawPage = Number(paramMap.get('page'));
  const rawSize = Number(paramMap.get('size'));
  const defaultSize = defaults.size ?? DEFAULT_LIST_QUERY.size;

  return {
    page: Number.isFinite(rawPage) && rawPage >= 0 ? Math.floor(rawPage) : (defaults.page ?? 0),
    size: Number.isFinite(rawSize) && rawSize > 0 ? Math.min(100, Math.floor(rawSize)) : defaultSize,
    q: (paramMap.get('q') ?? defaults.q ?? '').trim(),
    status: (paramMap.get('status') as TStatus | null) ?? defaults.status ?? '',
    sort: paramMap.get('sort') ?? defaults.sort ?? '',
  };
}

export function navigateWithQueryParams<TStatus extends string = string>(
  router: Router,
  route: ActivatedRoute,
  patch: Partial<ListQueryState<TStatus>>,
): Promise<boolean> {
  const queryParams: Params = {};
  if (patch.page !== undefined) queryParams['page'] = patch.page > 0 ? patch.page : null;
  if (patch.size !== undefined) queryParams['size'] = patch.size !== 20 ? patch.size : null;
  if (patch.q !== undefined) queryParams['q'] = patch.q.trim() || null;
  if (patch.status !== undefined) queryParams['status'] = patch.status || null;
  if (patch.sort !== undefined) queryParams['sort'] = patch.sort || null;

  return router.navigate([], {
    relativeTo: route,
    queryParams,
    queryParamsHandling: 'merge',
    replaceUrl: true,
  });
}
