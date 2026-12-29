"""Optional Playwright check on a clean local demo, using its fictional accounts only."""
from playwright.sync_api import sync_playwright,expect
import os
from pathlib import Path

shots = Path(__file__).resolve().parents[1] / ".wissal-run"
shots.mkdir(exist_ok=True)
with sync_playwright() as p:
    b=p.chromium.launch(executable_path=os.environ.get('CHROMIUM_PATH'), headless=True)
    for width,height in [(1440,920),(390,844),(320,760)]:
        page=b.new_page(viewport={"width":width,"height":height},locale='fr-FR')
        page.set_default_timeout(15000)
        errors = []
        page.on('pageerror', lambda err: errors.append(str(err)))
        page.on('response',lambda res: print('HTTP',res.status,res.url[:46]) if res.status>=400 else None)
        page.goto('http://127.0.0.1:19080/index.html')
        expect(page.locator('article')).to_have_count(8)
        page.evaluate('document.fonts.ready')
        page.screenshot(path=shots / f'store{width}.png',full_page=True)
        print(width,page.evaluate('document.documentElement.scrollWidth'),flush=True)
        assert page.evaluate('document.documentElement.scrollWidth')<=width
        if width==320:
            assert not errors, errors
            page.close()
            continue
        btn=lambda l:page.get_by_role('button',name=l,exact=True)
        btn('Audio').click()
        expect(page.locator('article')).to_have_count(1)
        btn('Tout').click()
        search=page.locator('[type=search]')
        search.fill('SP667')
        expect(page.locator('article')).to_have_count(1)
        expect(btn('Ajouter Nova 70 SE')).to_be_disabled()
        search.fill('')
        btn('Favori · Nova 70 SE').click()
        btn('Favoris').click()
        expect(page.locator('article')).to_have_count(1)
        btn('Favoris').click()
        btn('Voir les configurations').click()
        page.locator('.option').last.click()
        btn('Ajouter au panier').click()
        expect(page.locator('.line')).to_contain_text('L7400-I7')
        btn('Continuer mes achats').click()
        btn('Ajouter Latitude 7400').click()
        expect(page.locator('.line')).to_have_count(2)
        btn('Commander').click()
        page.get_by_label('Mot de passe',exact=True).fill('demo-local-only')
        btn('Se connecter').click()
        expect(btn('Valider la commande')).to_be_enabled()
        page.locator('[name=wilaya]').select_option('Alger')
        expect(page.locator('.total strong').last).to_contain_text('665,79')
        page.screenshot(path=shots / f'checkout{width}.png')
        page.locator('[name=mode]').select_option('PICKUP')
        expect(page.locator('.total strong').last).to_contain_text('065,79')
        btn('Valider la commande').click()
        expect(page.locator('.info')).to_contain_text('En attente')
        btn('Annuler la commande').click()
        expect(page.locator('.info')).to_contain_text('Annulée')
        btn('Fermer').click()
        btn('Compte').click()
        page.locator('dialog .primary').click()
        expect(page.locator('.info')).to_contain_text('Annulée')
        assert not errors, errors
        print('PASS through cancellation',width,flush=True)
        page.close()
    b.close()
