import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';

export interface Category {id: number; name: string}
export interface Variant {
  variantId: number; productId: number; categoryId: number;
  brand: string; product: string; sku: string; manufacturerReference: string | null;
  processor: string | null; ram: string | null; storage: string | null; color: string | null;
  price: number; stock: number; currency: string;
}
export interface Line {id: number; variantId: number; quantity: number; price: number}
export interface Cart {uuid: string; version: number; items: Line[]; subtotal: number}
export interface Destination {mode: 'HOME'|'PICKUP'; wilaya: 'Alger'|'Setif'}
interface Totals extends Destination {subtotal: number; deliveryFee: number; totalAmount: number}
export interface Quote extends Totals {cartVersion: number}
export interface Order extends Totals {orderId: number; status: string}
type Data<T> = {data: T};

@Injectable({providedIn: 'root'})
export class StoreApi {
  private readonly http = inject(HttpClient);
  // Demo credentials and cart capabilities live in memory for this tab only.
  private token = '';
  private request<T>(method: string, path: string, body?: unknown, headers: Record<string,string> = {}) {
    if (this.token) headers['Authorization'] = 'Bearer ' + this.token;
    return firstValueFrom(this.http.request<T>(method, '/api/v1/' + path, {body, headers}));
  }

  async catalogue() {
    const [categories, page] = await Promise.all([
      this.request<Data<Category[]>>('GET', 'product/list/categories'),
      this.request<Data<{items: Variant[]; hasNext: boolean}>>('GET', 'product/catalogue?size=100')
    ]);
    // The local fixture fits on one page. Do not show a partial list as a complete catalogue.
    if (page.data.hasNext) throw Error('Catalogue trop grand pour cette démonstration.');
    return {categories: categories.data, variants: page.data.items};
  }
  async login(username: string, password: string, guest?: Cart) {
    const result = await this.request<Data<string>>('POST', 'auth/login', {username, password});
    this.token = result.data;
    try {
      const me = await this.request<{role: string}>('GET', 'auth/me');
      if (me.role !== 'ROLE_CUSTOMER') throw Error('Utilisez le compte client.');
      return guest ? await this.request<Cart>('POST', 'cart/' + guest.uuid + '/associate') : null;
    } catch (err) {
      this.logout();
      throw err;
    }
  }
  logout() { this.token = ''; }
  add(variantId: number, cart: Cart | null) {
    return this.request<Cart>('POST', 'cart/add', {variantId, quantity: 1},
      cart ? {'X-CART-ID':cart.uuid} : {});
  }
  edit(cart: Cart, line: Line, quantity: number) {
    return this.request<Cart>(quantity ? 'PATCH' : 'DELETE', 'cart/' + cart.uuid + '/items/' + line.id,
      quantity ? {quantity} : undefined);
  }
  quote(cart: Cart, destination: Destination) {
    return this.request<Quote>('POST', 'order/quote', destination, {'X-CART-ID':cart.uuid});
  }
  place(cart: Cart, quote: Quote, address: string, phone: string, key: string) {
    const {mode, wilaya, totalAmount, cartVersion} = quote;
    return this.request<Order>('POST', 'order/cash', {mode, wilaya, address, phone, cartVersion, totalAmount},
      {'X-CART-ID':cart.uuid,'Idempotency-Key':key});
  }
  status(id: number, cancel = false) {
    return this.request<Order>(cancel ? 'POST' : 'GET', 'order/' + id + (cancel ? '/cancel' : ''));
  }
}
