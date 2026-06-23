import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class PowerService {
  private apiUrl = environment.apiUrl;
  constructor(private http: HttpClient) {}
  shutdown() { return this.http.post(`${this.apiUrl}/power/shutdown`, {}); }
}


