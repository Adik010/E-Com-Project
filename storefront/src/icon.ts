import { Component, Input } from '@angular/core';
const paths = {
  search:'M20 20l-5-5 M17 10a7 7 0 1 1-14 0 7 7 0 1 1 14 0',
  user:'M8 7a4 4 0 1 0 8 0 4 4 0 1 0-8 0 M4 21v-1a8 6 0 0 1 16 0v1',
  heart:'M12 21 3 12C-2 5 7-1 12 6 17-1 26 5 21 12Z',
  bag:'M4 7h16l1 14H3L4 7z M8 9V6a4 4 0 1 1 8 0v3',
  arrow:'M4 12h16m-6-6 6 6-6 6', close:'M5 5l14 14M5 19 19 5',
  plus:'M5 12h14M12 5v14', minus:'M5 12h14',
  filter:'M3 7h3m4 0h11M3 17h11m4 0h3 M6 7a2 2 0 1 0 4 0 2 2 0 1 0-4 0 M14 17a2 2 0 1 0 4 0 2 2 0 1 0-4 0',
  check:'M4 12l6 6L20 6', box:'M3 7 12 2l9 5-9 5z M3 7v10l9 5 9-5V7M12 12v10M7 5l9 5',
  truck:'M3 17H2V5h12v12H8m6-9h4l4 5v4h-2m-6 0h2M4 18a2 2 0 1 0 4 0 2 2 0 1 0-4 0M16 18a2 2 0 1 0 4 0 2 2 0 1 0-4 0'
};
@Component({selector:'ws-icon',template:`<svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round" stroke-width="1.8"><path [attr.d]="paths[name]"/></svg>`})
export class Icon {
  readonly paths = paths;
  @Input({required:true}) name!: keyof typeof paths;
}
