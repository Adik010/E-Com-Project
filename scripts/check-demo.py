"""Exercise the local fixture through the real gateway. Use only on demo.py's disposable run."""
import json
from urllib.request import Request, urlopen
from urllib.error import HTTPError
from uuid import uuid4

BASE = 'http://127.0.0.1:19080/api/v1/'


def request(path, body=None, *, token=None, cart=None, method=None, key=None, expect=200):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    if cart:
        headers['X-CART-ID'] = cart
    if key:
        headers['Idempotency-Key'] = key
    data = None if body is None else json.dumps(body).encode()
    req = Request(BASE + path, data=data, headers=headers, method=method)
    try:
        reply = urlopen(req, timeout=20)
    except HTTPError as exc:
        reply = exc
    with reply:
        if reply.status != expect:
            raise AssertionError(f"{req.method} {path.split('/')[0]} expected {expect}, got {reply.status}. "
                                 f"Correlation ID {reply.headers.get('X-Correlation-ID')}")
        if expect < 400:
            return json.loads(reply.read())


def login(name):
    return request('auth/login', {'username': name, 'password': 'demo-local-only'})['data']


def available():
    return request('product/variants/102')['data']['availableQuantity']


def main():
    assert request('product/catalogue?keyword=sp662')['data']['items'][0]['variantId'] == 101
    assert request('product/catalogue?keyword=sp667&inStock=true')['data']['items'] == []
    request('cart/add', {'quantity': 1, 'variantId': 110}, expect=409)
    starting_stock = available()
    basket = request('cart/add', {'quantity': 1, 'variantId': 102, 'price': 1})
    assert basket['subtotal'] == 74900
    guest = basket['uuid']
    for variant in (102, 109):
        basket = request('cart/add', {'quantity': 1, 'variantId': variant}, cart=guest)
    assert len(basket['items']) == 2 and basket['subtotal'] == 237965.79
    print('PASS  Reference search, availability, two configurations, merged quantities, server prices')
    client = login('client')
    staff = login('staff')
    other = 'test-' + uuid4().hex[:10]
    request('auth/customer_signup', {'username':other,'name':other,'password':'demo-local-only',
            'email':other+'@example.invalid'}, expect=201)
    outsider = login(other)
    owned = request('cart/' + guest + '/associate', method='POST', token=client)
    cid = owned['uuid']
    assert cid != guest
    request('cart/' + guest, expect=404)
    request('cart/' + cid, token=outsider, expect=404)
    request('order/quote', {'mode':'HOME','wilaya':'Setif'}, cart=cid, expect=401)
    dest = {'mode':'HOME','wilaya':'Alger'}
    quote = request('order/quote', dest, token=client, cart=cid)
    assert quote['deliveryFee'] == 600 and quote['totalAmount'] == 238565.79
    print('PASS  Guest association, ownership, login gate and Algiers delivery quote')
    body = dict(dest, address='Adresse fictive', phone='0550000000',
                cartVersion=quote['cartVersion'], totalAmount=quote['totalAmount'])
    line = next(i for i in owned['items'] if i['variantId'] == 102)
    request(f"cart/{cid}/items/{line['id']}", {'quantity':1}, token=client, method='PATCH')
    request('order/cash', body, token=client, cart=cid, key=str(uuid4()), expect=409)
    quote = request('order/quote', dest, token=client, cart=cid)
    body.update(cartVersion=quote['cartVersion'], totalAmount=quote['totalAmount'])
    key = str(uuid4())
    placed = request('order/cash', body, token=client, cart=cid, key=key)
    assert placed['status'] == 'PENDING_CONFIRMATION' and placed['totalAmount'] == 163665.79
    assert request('order/cash', body, token=client, cart=cid, key=key) == placed
    assert available() == starting_stock - 1
    assert not request('cart/' + cid, token=client)['items']
    path = 'order/' + str(placed['orderId'])
    request(path, token=outsider, expect=404)
    request(path+'/confirm', token=client, method='POST', expect=403)
    for _ in range(2):
        assert request(path+'/cancel', token=client, method='POST')['status'] == 'CANCELLED'
    assert available() == starting_stock
    print('PASS  Stale quote, idempotent placement, owner-only status, cancellation and stock release')
    basket = request('cart/add', {'quantity':1, 'variantId':106}, token=client)
    cid = basket['uuid']
    dest = {'mode':'PICKUP', 'wilaya':'Setif'}
    quote = request('order/quote', dest, token=client, cart=cid)
    assert quote['deliveryFee'] == 0 and quote['totalAmount'] == 700
    body.update(**dest, address='Point test', cartVersion=quote['cartVersion'], totalAmount=quote['totalAmount'])
    order = request('order/cash', body, token=client, cart=cid, key=str(uuid4()))
    path = 'order/' + str(order['orderId'])
    assert request(path+'/confirm', token=staff, method='POST')['status'] == 'CONFIRMED'
    request(path+'/cancel', token=client, method='POST', expect=409)
    assert request(path+'/collect', token=staff, method='POST')['status'] == 'COLLECTED'
    assert request(path, token=client)['status'] == 'COLLECTED'
    print('PASS  Pickup, staff confirmation and cash collection in disposable test data')


if __name__ == '__main__':
    if not __debug__:
        raise SystemExit('Enable Python assertions to run these checks.')
    main()
