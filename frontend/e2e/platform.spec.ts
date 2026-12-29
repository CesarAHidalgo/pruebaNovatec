import { test, expect, Page, APIRequestContext } from '@playwright/test';
import { randomUUID } from 'node:crypto';

const unique = () => randomUUID().replaceAll('-', '').slice(0, 10).toUpperCase();
function product() {
  const id = unique();
  return {code: `E2E_${id}`, name: `Plan ${id}`, type: 'CDT', description: 'Producto sintético para pruebas de interfaz.',
    annualRate: Number('9.' + Date.now().toString().slice(-4)), minimumAmount: 100000, currency: 'COP', status: 'ACTIVE'};
}
async function createProduct(request: APIRequestContext) {
  const p = product(); const response = await request.post('/api/products', {data: p});
  expect(response.status()).toBe(201); return p;
}
async function selectProduct(page: Page, p: ReturnType<typeof product>) {
  await page.getByRole('button', {name: 'Catálogo', exact: true}).click();
  await page.getByLabel('Tipo de producto').selectOption(p.type);
  await page.getByLabel('Tasa desde (%)').fill(String(p.annualRate));
  await page.getByLabel('Tasa hasta (%)').fill(String(p.annualRate));
  await page.getByRole('button', {name: 'Filtrar', exact: true}).click();
  await page.getByRole('button', {name: `Solicitar ${p.name}`, exact: true}).click();
}
async function findProductRow(page: Page, name: string) {
  for (let i = 0; i < 40; i++) {
    await expect(page.getByRole('table')).toBeVisible();
    await expect(page.getByRole('status').filter({hasText: 'Consultando catálogo'})).toHaveCount(0);
    const row = page.getByRole('row').filter({hasText: name});
    if (await row.count()) return row;
    const next = page.getByRole('button', {name: 'Siguiente', exact: true});
    if (!await next.isEnabled()) break;
    const currentPage = await page.locator('.pagination > span').innerText();
    await next.click();
    await expect(page.locator('.pagination > span')).not.toHaveText(currentPage);
  }
  throw new Error('Product not found in paginated management list: ' + name);
}

test('crear y editar producto, rechazo, pendiente, duplicado y aprobación desde la interfaz', async ({page}) => {
  const p = product(); const document = 'DOC' + unique();
  await page.goto('/');
  await page.getByRole('button', {name: 'Gestión de productos', exact: true}).click();
  await page.getByRole('button', {name: '+ Nuevo producto', exact: true}).click();
  await page.getByLabel('Código', {exact: true}).fill(p.code);
  await page.getByLabel('Nombre', {exact: true}).fill(p.name);
  await page.getByRole('combobox', {name: 'Tipo', exact: true}).selectOption('CDT');
  await page.getByLabel('Tasa anual (%)', {exact: true}).fill(String(p.annualRate));
  await page.getByLabel('Monto mínimo', {exact: true}).fill('100000');
  await page.getByLabel('Descripción', {exact: true}).fill(p.description);
  await page.getByRole('button', {name: 'Guardar producto'}).click();
  await expect(page.getByRole('status').filter({hasText: 'Producto guardado correctamente.'})).toBeVisible();
  const row = await findProductRow(page, p.name);
  await row.getByRole('button', {name: 'Editar', exact: true}).click();
  await expect(page.getByLabel('Código', {exact: true})).toHaveAttribute('readonly', '');
  await page.getByLabel('Descripción', {exact: true}).fill('Condiciones actualizadas desde la interfaz.');
  await page.getByRole('button', {name: 'Guardar producto'}).click();
  await expect(page.getByRole('heading', {name: 'Editar producto'})).toHaveCount(0);
  await selectProduct(page, p);
  await page.getByLabel('Número de documento', {exact: true}).fill(document);
  await page.getByLabel('Monto inicial', {exact: true}).fill('50000');
  await page.getByRole('button', {name: 'Enviar solicitud'}).click();
  await expect(page.getByRole('status')).toContainText('Solicitud rechazada');
  await expect(page.getByRole('status')).toContainText('monto inicial inferior al mínimo');
  await page.getByRole('button', {name: 'Nueva solicitud'}).click();
  await page.getByLabel('Monto inicial', {exact: true}).fill('100000');
  await page.getByRole('button', {name: 'Enviar solicitud'}).click();
  await expect(page.getByRole('status')).toContainText('Solicitud registrada');
  await page.getByRole('button', {name: 'Nueva solicitud'}).click();
  await page.getByRole('button', {name: 'Enviar solicitud'}).click();
  await expect(page.getByRole('alert')).toContainText('ya tiene una solicitud pendiente');
  await page.getByRole('button', {name: 'Mis solicitudes', exact: true}).click();
  await expect(page.getByRole('heading', {name: 'Tus solicitudes, en un solo lugar.'})).toBeVisible();
  await page.getByLabel('Número de documento', {exact: true}).fill(document);
  await page.getByRole('button', {name: 'Consultar solicitudes', exact: true}).click();
  await expect(page.getByRole('row').filter({hasText: p.code})).toHaveCount(2);
  await page.getByRole('button', {name: 'Aprobar', exact: true}).click();
  await expect(page.getByRole('status').filter({hasText: 'Solicitud aprobada correctamente'})).toBeVisible();
  await expect(page.getByText('Aprobada', {exact: true})).toBeVisible();
  await expect(page.getByRole('button', {name: 'Aprobar', exact: true})).toHaveCount(0);
});

test('desactivar y reactivar desde gestión propaga el rechazo por RabbitMQ', async ({page, request}) => {
  const p = await createProduct(request); const document = 'DOC' + unique();
  const created = await request.post('/api/applications', {data: {customerDocument: document, productCode: p.code, initialAmount: 100000, currency: 'COP'}});
  expect(created.status()).toBe(201); const application = await created.json();
  page.on('dialog', dialog => dialog.accept());
  await page.goto('/'); await page.getByRole('button', {name: 'Gestión de productos', exact: true}).click();
  const row = await findProductRow(page, p.name);
  await row.getByRole('button', {name: 'Desactivar', exact: true}).click();
  await expect(page.getByRole('status').filter({hasText: 'Producto desactivado'})).toBeVisible();
  await expect.poll(async () => (await (await request.get('/api/applications/' + application.id)).json()).status).toBe('REJECTED');
  await page.getByRole('button', {name: 'Inactivos', exact: true}).click();
  const inactive = await findProductRow(page, p.name);
  await expect(inactive.getByRole('button', {name: 'Editar', exact: true})).toBeDisabled();
  await inactive.getByRole('button', {name: 'Reactivar', exact: true}).click();
  await expect(page.getByRole('status').filter({hasText: 'Producto reactivado'})).toBeVisible();
  await page.getByRole('button', {name: 'Mis solicitudes', exact: true}).click();
  await expect(page.getByRole('heading', {name: 'Tus solicitudes, en un solo lugar.'})).toBeVisible();
  await page.getByLabel('Número de documento', {exact: true}).fill(document);
  await page.getByRole('button', {name: 'Consultar solicitudes', exact: true}).click();
  await expect(page.getByText('producto desactivado', {exact: true})).toBeVisible();
});

test('validación de campos evita enviar solicitudes incompletas', async ({page, request}) => {
  const p = await createProduct(request); await page.goto('/'); await selectProduct(page, p);
  let writes = 0;
  page.on('request', request => {if (request.method() === 'POST' && request.url().endsWith('/api/applications')) writes++;});
  await page.getByLabel('Número de documento', {exact: true}).fill('!');
  await page.getByLabel('Monto inicial', {exact: true}).fill('-1');
  await page.getByRole('button', {name: 'Enviar solicitud'}).click();
  await expect(page.getByText('Usa entre 3 y 30 letras, números o guiones.', {exact: true})).toBeVisible();
  await expect(page.getByText('Ingresa un monto no negativo con máximo dos decimales.', {exact: true})).toBeVisible();
  expect(writes).toBe(0);
});

test('un 503 conserva el formulario y permite reintentar sin simular éxito', async ({page, request}) => {
  const p = await createProduct(request); await page.goto('/'); await selectProduct(page, p);
  const document = 'DOC' + unique();
  await page.getByLabel('Número de documento', {exact: true}).fill(document);
  await page.route('**/api/applications', route => route.fulfill({status: 503, contentType: 'application/problem+json', body: JSON.stringify({detail: 'Productos temporalmente suspendido. Intenta más tarde.'})}));
  await page.getByRole('button', {name: 'Enviar solicitud'}).click();
  await expect(page.getByRole('alert')).toContainText('temporalmente suspendido');
  await expect(page.getByLabel('Número de documento', {exact: true})).toHaveValue(document);
  await expect(page.getByText('Solicitud registrada', {exact: true})).toHaveCount(0);
  await page.unroute('**/api/applications');
  await page.getByRole('button', {name: 'Enviar solicitud'}).click();
  await expect(page.getByRole('status')).toContainText('Solicitud registrada');
});

test('catálogo vacío permite cargar datos de demostración reales', async ({page}) => {
  await page.route('**/api/products?**', route => route.fulfill({contentType: 'application/json', body: JSON.stringify({content: [], number: 0, size: 6, totalElements: 0, totalPages: 0})}), {times: 1});
  await page.goto('/');
  await expect(page.getByRole('heading', {name: 'No encontramos productos'})).toBeVisible();
  await page.getByRole('button', {name: 'Cargar catálogo de demostración', exact: true}).click();
  await expect(page.locator('.product-card').first()).toBeVisible();
});

test('móvil: catálogo y formulario utilizables sin desbordamiento horizontal', async ({page, request}, testInfo) => {
  const p = await createProduct(request); await page.setViewportSize({width: 390, height: 844});
  await page.goto('/'); await selectProduct(page, p);
  await expect(page.getByLabel('Número de documento', {exact: true})).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
  await page.screenshot({path: testInfo.outputPath('mobile.png'), fullPage: true});
});

test('escritorio: catálogo renderiza sin errores JavaScript', async ({page}, testInfo) => {
  const errors: string[] = []; page.on('pageerror', error => errors.push(error.message));
  await page.goto('/'); await expect(page.locator('.product-card').first()).toBeVisible();
  await expect(page.getByRole('heading', {name: 'Más posibilidades para tus planes.'})).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
  await page.screenshot({path: testInfo.outputPath('desktop.png'), fullPage: true});
  expect(errors).toEqual([]);
});

test('Swagger carga los contratos navegables de ambos microservicios', async ({page}) => {
  const products = process.env['PRODUCTS_URL'] ?? 'http://localhost:8081';
  const applications = process.env['APPLICATIONS_URL'] ?? 'http://localhost:8082';
  await page.goto(products + '/swagger-ui/index.html');
  await expect(page.getByRole('heading', {name: /Catálogo de productos/})).toBeVisible();
  await expect(page.locator('.opblock-post').first()).toBeVisible();
  await page.goto(applications + '/swagger-ui/index.html');
  await expect(page.getByRole('heading', {name: /Solicitudes de apertura/})).toBeVisible();
  await expect(page.locator('.opblock-post').first()).toBeVisible();
});
