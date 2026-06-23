import { Injectable } from '@angular/core';
import { BehaviorSubject } from 'rxjs';

export interface Theme {
  name: string;
  properties: {
    [key: string]: string;
  };
}

@Injectable({
  providedIn: 'root'
})
export class ThemeService {
  private darkTheme: Theme = {
    name: 'dark',
    properties: {
      '--primary-bg': '#1A1A1A',
      '--secondary-bg': '#2C2C2C',
      '--card-bg': '#2C2C2C',
      '--primary-text': '#FFFFFF',
      '--secondary-text': '#B0B0B0',
      '--accent-blue': '#4A9EFF',
      '--accent-green': '#4CAF50',
      '--accent-orange': '#FF9800',
      '--accent-red': '#F44336',
      '--border-color': '#404040',
      '--hover-bg': '#3A3A3A',
      '--shadow': '0 4px 12px rgba(0, 0, 0, 0.3)',
      '--chart-bg': '#1E1E1E',
      '--gradient-start': '#2C2C2C',
      '--gradient-end': '#1A1A1A'
    }
  };

  private lightTheme: Theme = {
    name: 'light',
    properties: {
      '--primary-bg': '#FFFFFF',
      '--secondary-bg': '#F5F5F5',
      '--card-bg': '#FFFFFF',
      '--primary-text': '#1A1A1A',
      '--secondary-text': '#666666',
      '--accent-blue': '#2196F3',
      '--accent-green': '#4CAF50',
      '--accent-orange': '#FF9800',
      '--accent-red': '#F44336',
      '--border-color': '#E0E0E0',
      '--hover-bg': '#F0F0F0',
      '--shadow': '0 4px 12px rgba(0, 0, 0, 0.1)',
      '--chart-bg': '#FAFAFA',
      '--gradient-start': '#FFFFFF',
      '--gradient-end': '#F5F5F5'
    }
  };

  private currentThemeSubject = new BehaviorSubject<Theme>(this.darkTheme);
  public currentTheme$ = this.currentThemeSubject.asObservable();

  constructor() {
    // Detect browser theme preference
    const browserPrefersDark = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
    
    // Load saved theme from localStorage or use browser preference
    const savedTheme = localStorage.getItem('theme') || (browserPrefersDark ? 'dark' : 'light');
    this.setTheme(savedTheme as 'dark' | 'light');
    
    // Listen for browser theme changes
    if (window.matchMedia) {
      window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', (e) => {
        // Only auto-switch if user hasn't manually set a theme
        if (!localStorage.getItem('theme')) {
          this.setTheme(e.matches ? 'dark' : 'light');
        }
      });
    }
  }

  setTheme(themeName: 'dark' | 'light'): void {
    const theme = themeName === 'dark' ? this.darkTheme : this.lightTheme;
    
    // Apply CSS custom properties to document root
    Object.keys(theme.properties).forEach(property => {
      document.documentElement.style.setProperty(property, theme.properties[property]);
    });
    
    // Update body class for theme-specific styles
    document.body.className = `theme-${theme.name}`;
    
    // Save to localStorage
    localStorage.setItem('theme', themeName);
    
    // Update subject
    this.currentThemeSubject.next(theme);
  }

  toggleTheme(): void {
    const currentTheme = this.currentThemeSubject.value;
    const newTheme = currentTheme.name === 'dark' ? 'light' : 'dark';
    this.setTheme(newTheme);
  }

  getCurrentTheme(): Theme {
    return this.currentThemeSubject.value;
  }

  isDarkMode(): boolean {
    return this.currentThemeSubject.value.name === 'dark';
  }
}
