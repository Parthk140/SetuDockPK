import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';

export interface DecompileResponse {
  success: boolean;
  path: string;
  content: string;
  mode: 'source' | 'decompiled' | '';
  message?: string;
}

@Injectable({
  providedIn: 'root'
})
export class DecompileService {
  private apiUrl = environment.apiUrl;

  constructor(private http: HttpClient) {}

  decompile(containerId: string, path: string): Observable<DecompileResponse> {
    return this.http.post<DecompileResponse>(`${this.apiUrl}/decompile`, {
      containerId,
      path
    });
  }
}
