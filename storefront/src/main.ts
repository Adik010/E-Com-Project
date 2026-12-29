import { Component, ElementRef, ViewChild, computed, inject, signal } from '@angular/core';
import { bootstrapApplication } from '@angular/platform-browser';
import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Cart, Category, Destination, Line, Order, Quote, StoreApi, Variant } from './api';
import { Icon } from './icon';

type Panel = 'details' | 'cart' | 'account' | 'checkout' | 'order';
const money = new Intl.NumberFormat('fr-DZ', {maximumFractionDigits: 2});
const normalize = (text: string) => text.toLocaleLowerCase('fr').normalize('NFD').replace(/[\u0300-\u036f]/g, '');
const art: Record<string,string> = {PH:'phone', PC:'laptop', AU:'headphones', SC:'monitor',
  PR:'printer', TK:'toner', MS:'mouse', FR:'fridge'};

@Component({selector: 'ws-shop', imports:[FormsModule, Icon], templateUrl:'./shop.html'})
class Shop {
  private api = inject(StoreApi);
  @ViewChild('drawer') drawer!: ElementRef<HTMLDialogElement>;
  categories = signal<Category[]>([]);
  variants = signal<Variant[]>([]);
  category = signal(0);
  search = signal('');
  onlyStock = signal(false);
  onlySaved = signal(false);
  saved = signal<number[]>([]);
  sort = signal('default');
  cart = signal<Cart | null>(null);
  selected = signal<Variant | null>(null);
  panel = signal<Panel>('cart');
  error = signal('');
  loading = signal(true);
  busy = signal(false);
  signedIn = signal(false);
  quote = signal<Quote | null>(null);
  order = signal<Order | null>(null);
  destination: Destination = {mode: 'HOME', wilaya:'Setif'};
  address = 'Adresse de démonstration';
  phone = '0550000000';
  username = 'client';
  password = '';
  private checkoutAfterLogin = false;
  private attempt = '';
  private attemptInputs = '';
  statusText: Record<string,string> = {
    PENDING_CONFIRMATION:'En attente de confirmation', CONFIRMED:'Confirmée, paiement à la réception',
    COLLECTED:'Paiement reçu', CANCELLED:'Annulée', CANCELLING:'Annulation en cours'
  };

  featured = computed(() => this.variants().find(v => v.sku === 'WS-PC-I5'));
  count = computed(() => this.cart()?.items.reduce((n,i) => n + i.quantity, 0) || 0);
  visible = computed(() => {
    const terms = normalize(this.search().trim()).split(/\s+/);
    const groups = new Map<number, Variant>();
    // Filter before grouping so a reference search selects the matching configuration.
    for (const v of this.variants()) {
      if (this.category() && v.categoryId !== this.category()) continue;
      if (this.onlyStock() && !v.stock) continue;
      if (this.onlySaved() && !this.saved().includes(v.productId)) continue;
      const text = normalize([v.product, v.brand, v.sku, v.manufacturerReference, this.spec(v)].join(' '));
      if (!terms.every(t => text.includes(t))) continue;
      const previous = groups.get(v.productId);
      if (!previous || (!previous.stock && v.stock)) groups.set(v.productId, v);
    }
    const result = Array.from(groups.values());
    if (this.sort() !== 'default') result.sort((a,b) => (a.price-b.price) * (this.sort()==='asc' ? 1 : -1));
    return result;
  });

  constructor() {
    this.load().catch(() => this.error.set('Catalogue indisponible. Vérifiez les services locaux.'))
      .finally(() => this.loading.set(false));
  }
  private async load() {
    const data = await this.api.catalogue();
    this.categories.set(data.categories);
    this.variants.set(data.variants);
  }
  reset() {
    this.category.set(0); this.search.set(''); this.onlyStock.set(false);
    this.onlySaved.set(false); this.sort.set('default');
  }
  money(value: number) { return money.format(value) + ' DZD'; }
  image(v: Variant) { return 'art/' + (art[v.sku.split('-')[1]] || 'laptop') + '.svg'; }
  spec(v: Variant) { return [v.processor, v.ram, v.storage, v.color].filter(Boolean).join(' · '); }
  options(v: Variant) { return this.variants().filter(i => i.productId === v.productId); }
  variant(line: Line) { return this.variants().find(v => v.variantId === line.variantId); }
  toggle(id: number) {
    this.saved.update(ids => ids.includes(id) ? ids.filter(i => i !== id) : [...ids, id]);
  }
  open(panel: Panel, item?: Variant) {
    if (item) this.selected.set(item);
    if (panel === 'account') this.checkoutAfterLogin = false;
    this.error.set('');
    this.panel.set(panel);
    if (!this.drawer.nativeElement.open) this.drawer.nativeElement.showModal();
    this.drawer.nativeElement.scrollTop = 0;
  }
  close() { this.drawer.nativeElement.close(); this.error.set(''); }
  async run(action: () => Promise<void>) {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    try { await action(); }
    catch (e) {
      let message = 'Service temporairement indisponible. Réessayez.';
      if (e instanceof HttpErrorResponse) {
        if (e.status === 409) message = 'Stock, prix ou panier modifié. Vérifiez les quantités et recalculez le total.';
        if (e.status === 401 || e.status === 403) message = 'Connexion refusée. Vérifiez vos identifiants.';
        if (e.status === 400) message = 'Vérifiez les informations saisies.';
        if (e.status === 429) message = 'Trop de demandes. Réessayez dans une minute.';
      } else if (e instanceof Error) message = e.message;
      this.error.set(message);
    } finally { this.busy.set(false); }
  }
  add(v: Variant) {
    this.open('cart');
    this.run(async () => this.setCart(await this.api.add(v.variantId, this.cart())));
  }
  edit(line: Line, quantity: number) {
    this.run(async () => this.setCart(await this.api.edit(this.cart()!, line, quantity)));
  }
  private setCart(cart: Cart | null) {
    this.cart.set(cart);
    this.quote.set(null);
    this.attemptInputs = '';
  }
  login() {
    this.run(async () => {
      const basket = await this.api.login(this.username, this.password, this.cart() ?? undefined);
      this.password = '';
      this.signedIn.set(true);
      this.setCart(basket);
      if (this.checkoutAfterLogin) {
        this.open('checkout');
        await this.refreshQuote();
      } else this.close();
    });
  }
  logout() {
    this.api.logout(); this.signedIn.set(false); this.setCart(null);
    this.order.set(null); this.close();
  }
  checkout() {
    if (!this.signedIn()) {
      this.open('account');
      this.checkoutAfterLogin = true;
      return;
    }
    this.open('checkout');
    this.requote();
  }
  requote() { this.run(() => this.refreshQuote()); }
  private async refreshQuote() {
    this.quote.set(null);
    this.quote.set(await this.api.quote(this.cart()!, this.destination));
  }
  place() {
    const quote = this.quote();
    if (!quote || !this.cart()) return;
    this.run(async () => {
      // Keep the request key on a network retry, change it for a different purchase.
      const inputs = JSON.stringify([this.cart()!.uuid,quote,this.address,this.phone]);
      if (inputs !== this.attemptInputs) {
        this.attempt = crypto.randomUUID();
        this.attemptInputs = inputs;
      }
      const placed = await this.api.place(this.cart()!, quote, this.address, this.phone, this.attempt);
      this.order.set(placed);
      this.setCart(null);
      this.open('order');
      await this.load();
    });
  }
  status(cancel = false) {
    this.open('order');
    this.run(async () => {
      this.order.set(await this.api.status(this.order()!.orderId, cancel));
      await this.load();
    });
  }
}

bootstrapApplication(Shop, {providers:[provideHttpClient()]}).catch(console.error);
