import { inject, Injectable } from '@angular/core';
import {
  HttpClient,
  HttpParams,
} from '@angular/common/http';
import { catchError, map, Observable, throwError } from 'rxjs';
import { environment } from '@env/environment';
import { ApiRes, FilterQuery, FilterSort, ResponsePage } from '@core/models/common.model';
import { Movie, MovieRequest } from '@domain/movie/models/movie.model';

export interface TMDBMovie {
  id: number;
  title: string;
  poster_path?: string;
  release_date: string;
  vote_average?: number;
  overview?: string;
}

export interface TMDBMovieDetail extends TMDBMovie {
  original_title: string;
  backdrop_path?: string;
  runtime: number;
  original_language: string;
  origin_country: string[];
  genres: { name: string }[];
  imdb_id: string;
}

@Injectable({
  providedIn: 'root',
})
export class MovieService {
  URL = `${environment.apiUrl}/movie`;
  private apiMovie = `${this.URL}/tmdb`;
  private http = inject(HttpClient);

  getMovieLists(query?: string | FilterSort & FilterQuery) {
    let params = new HttpParams();
    if (query) {
      Object.entries(query).forEach(([key, value]) => {
        if (value !== undefined && value !== null) {
          params = params.set(key, value.toString());
        }
      });
    }
    return this.http
      .get<ApiRes<ResponsePage<Movie[]>>>(`${this.URL}`, { params })
      .pipe(
        map((res) => res.data),
        catchError(this.handleError<ResponsePage<Movie[]>>('movie')),
      );
  }

  saveMovie(movie: MovieRequest) {
    return this.http.post<ApiRes<Movie>>(`${this.URL}`, movie).pipe(
      map((res) => res.data),
      catchError(this.handleError<Movie>('movie')),
    );
  }

  findOneMovie(id: number) {
    return this.http.get<ApiRes<Movie>>(`${this.URL}/${id}`).pipe(
      map((res) => res.data),
      catchError(this.handleError<Movie>('movie')),
    );
  }

  updateMovie(id: number, movie: MovieRequest) {
    return this.http.put<ApiRes<Movie>>(`${this.URL}/${id}`, movie).pipe(
      map((res) => res.data),
      catchError(this.handleError<Movie>('movie')),
    );
  }

  removeMovie(id: number) {
    return this.http.delete<void>(`${this.URL}/${id}`).pipe(
      catchError(this.handleError<void>('movie')),
    );
  }

  searchMovies(query: string, language = 'en-US') {
    const params = new HttpParams()
      .set('query', query)
      .set('language', language)
      .set('page', '1');
    return this.http
      .get<ApiRes<{ results?: TMDBMovie[] }>>(`${this.apiMovie}/search`, { params })
      .pipe(map((res) => res.data.results ?? []));
  }

  getMovieDetails(id: number, language = 'en-US'): Observable<TMDBMovieDetail> {
    const params = new HttpParams().set('language', language);
    return this.http
      .get<ApiRes<TMDBMovieDetail>>(`${this.apiMovie}/${id}`, { params })
      .pipe(map((res) => res.data));
  }

  private handleError<T>(_operation = 'operation') {
    return (error: unknown): Observable<T> => {
      return throwError(() => error);
    };
  }
}
