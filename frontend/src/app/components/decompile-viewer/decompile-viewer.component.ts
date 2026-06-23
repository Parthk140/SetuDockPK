import { AfterViewInit, Component, Inject, OnInit } from '@angular/core';
import { MAT_DIALOG_DATA } from '@angular/material/dialog';

export interface DecompileViewerData {
  path: string;
  content: string;
  lineNumber?: number;
  mode: string;
}

@Component({
  selector: 'app-decompile-viewer',
  templateUrl: './decompile-viewer.component.html',
  styleUrls: ['./decompile-viewer.component.css']
})
export class DecompileViewerComponent implements OnInit, AfterViewInit {
  lines: string[] = [];

  constructor(@Inject(MAT_DIALOG_DATA) public data: DecompileViewerData) {}

  ngOnInit(): void {
    this.lines = (this.data.content || '').split('\n');
  }

  ngAfterViewInit(): void {
    if (!this.data.lineNumber) {
      return;
    }
    const target = document.getElementById(`decompile-line-${this.data.lineNumber}`);
    if (target) {
      target.scrollIntoView({ block: 'center', behavior: 'smooth' });
    }
  }

  isHighlighted(index: number): boolean {
    return (this.data.lineNumber || -1) === index + 1;
  }
}
