import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type {
  CorrectBatchRequest,
  DeliveryRequest,
  StaffResponse,
  StockBatchResponse,
  StockItemRequest,
  StockItemResponse,
  UpdateStockItemRequest,
} from '../api/schema'
import {
  AttentionLabel,
  Checkbox,
  Dialog,
  Field,
  fieldError,
  FormError,
  LoadError,
  Loading,
  PageTitle,
  primaryButton,
  secondaryButton,
} from '../components/ui'
import { formatLongDay } from '../time'
import { alertsOf, useStock, useStockChange } from './data'

type Open =
  | { kind: 'new' }
  | { kind: 'edit' | 'use' | 'deliver'; item: StockItemResponse }
  | { kind: 'correct'; item: StockItemResponse; batch: StockBatchResponse }

export function StockPage({ me }: { me: StaffResponse }) {
  const { t } = useTranslation()
  const stock = useStock(me)
  const [open, setOpen] = useState<Open>()
  const close = () => setOpen(undefined)

  if (stock.isPending) return <Loading />
  if (stock.isError) return <LoadError error={stock.error} retry={() => void stock.refetch()} />

  const active = stock.data.filter((item) => item.active)
  const needAttention = active.filter((item) => alertsOf(item).length > 0)
  const fine = active.filter((item) => alertsOf(item).length === 0)
  const inactive = stock.data.filter((item) => !item.active)
  const list = (items: StockItemResponse[]) => (
    <ul className="space-y-4">
      {items.map((item) => (
        <Item key={item.id} item={item} onOpen={setOpen} />
      ))}
    </ul>
  )

  return (
    <div className="max-w-3xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <PageTitle>{t('nav.stock')}</PageTitle>
        <button type="button" className={primaryButton} onClick={() => setOpen({ kind: 'new' })}>
          {t('stock.add')}
        </button>
      </div>
      {stock.data.length === 0 && <p className="text-muted">{t('stock.empty')}</p>}
      {needAttention.length > 0 && (
        <section className="space-y-3">
          <h2 className="text-lg font-semibold">{t('stock.needAttention')}</h2>
          {list(needAttention)}
        </section>
      )}
      {fine.length > 0 && (
        <section className="space-y-3">
          <h2 className="text-lg font-semibold">{t('stock.fine')}</h2>
          {list(fine)}
        </section>
      )}
      {inactive.length > 0 && (
        <details>
          <summary className="flex min-h-11 cursor-pointer items-center font-medium text-muted">
            {t('stock.inactive')} ({inactive.length})
          </summary>
          {list(inactive)}
        </details>
      )}
      {open?.kind === 'new' && <ItemForm onClose={close} />}
      {open?.kind === 'edit' && <ItemForm item={open.item} onClose={close} />}
      {open?.kind === 'use' && <UseForm item={open.item} onClose={close} />}
      {open?.kind === 'deliver' && <BatchForm item={open.item} onClose={close} />}
      {open?.kind === 'correct' && <BatchForm item={open.item} batch={open.batch} onClose={close} />}
    </div>
  )
}

function Item({ item, onOpen }: { item: StockItemResponse; onOpen: (open: Open) => void }) {
  const { t } = useTranslation()
  return (
    <li className="space-y-3 rounded-xl border border-blush bg-white p-4">
      <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
        <p className="flex flex-wrap items-center gap-x-3 gap-y-1">
          <span className="font-semibold">{item.name}</span>
          {alertsOf(item).map((alert) => (
            <AttentionLabel key={alert}>{t(`stock.alerts.${alert}`)}</AttentionLabel>
          ))}
        </p>
        <p>
          <span className="text-lg font-semibold">{item.usable}</span> {item.unit}{' '}
          <span className="text-sm text-muted">({t('stock.minimumIs', { count: item.minimum })})</span>
        </p>
      </div>
      {item.batches.length > 0 && (
        <ul className="divide-y divide-blush border-y border-blush">
          {item.batches.map((batch) => (
            <li key={batch.id} className="flex flex-wrap items-center justify-between gap-3 py-1">
              <span>
                {batch.quantity} {item.unit},{' '}
                <span className={batch.expiry === 'FINE' ? 'text-muted' : 'font-semibold'}>
                  {batch.expiresOn === null
                    ? t('stock.noExpiry')
                    : t(batch.expiry === 'EXPIRED' ? 'stock.expiredOn' : 'stock.expiresOn', {
                        day: formatLongDay(batch.expiresOn),
                      })}
                </span>
              </span>
              <button
                type="button"
                className="min-h-11 px-2 font-semibold text-primary underline-offset-4 hover:underline"
                aria-label={t('stock.correctBatch', { quantity: batch.quantity, name: item.name })}
                onClick={() => onOpen({ kind: 'correct', item, batch })}
              >
                {t('stock.correct')}
              </button>
            </li>
          ))}
        </ul>
      )}
      <div className="flex flex-wrap gap-3">
        {item.usable > 0 && (
          <button type="button" className={primaryButton} onClick={() => onOpen({ kind: 'use', item })}>
            {t('stock.use')}
          </button>
        )}
        {item.active && (
          <button type="button" className={secondaryButton} onClick={() => onOpen({ kind: 'deliver', item })}>
            {t('stock.deliver')}
          </button>
        )}
        <button type="button" className={secondaryButton} onClick={() => onOpen({ kind: 'edit', item })}>
          {t('stock.edit')}
        </button>
      </div>
    </li>
  )
}

function ItemForm({ item, onClose }: { item?: StockItemResponse; onClose: () => void }) {
  const { t } = useTranslation()
  const [name, setName] = useState(item?.name ?? '')
  const [unit, setUnit] = useState(item?.unit ?? '')
  const [minimum, setMinimum] = useState(String(item?.minimum ?? ''))
  const [active, setActive] = useState(item?.active ?? true)
  const save = useStockChange((body: StockItemRequest) => {
    if (!item) return api.post<StockItemResponse>('/api/stock', body)
    const update: UpdateStockItemRequest = { item: body, active, version: item.version }
    return api.put<StockItemResponse>(`/api/stock/${item.id}`, update)
  })
  const errorOf = (field: string) => fieldError(save.error, field) ?? fieldError(save.error, `item.${field}`)

  function submit(event: FormEvent) {
    event.preventDefault()
    save.mutate({ name, unit, minimum: Number(minimum) }, { onSuccess: onClose })
  }

  return (
    <Dialog title={item?.name ?? t('stock.newTitle')} onClose={onClose}>
      <form onSubmit={submit} className="space-y-5">
        <Field
          label={t('stock.name')}
          required
          maxLength={100}
          value={name}
          onChange={(event) => setName(event.target.value)}
          error={errorOf('name')}
        />
        <div className="grid gap-5 sm:grid-cols-2">
          <Field
            label={t('stock.unit')}
            required
            maxLength={20}
            hint={t('stock.unitHint')}
            value={unit}
            onChange={(event) => setUnit(event.target.value)}
            error={errorOf('unit')}
          />
          <Quantity
            label={t('stock.minimum')}
            hint={t('stock.minimumHint')}
            min={0}
            value={minimum}
            onChange={setMinimum}
            error={errorOf('minimum')}
          />
        </div>
        {item && <Checkbox label={t('stock.active')} checked={active} onChange={setActive} />}
        <FormError error={save.error} />
        <button type="submit" className={primaryButton} disabled={save.isPending}>
          {t('common.save')}
        </button>
      </form>
    </Dialog>
  )
}

function UseForm({ item, onClose }: { item: StockItemResponse; onClose: () => void }) {
  const { t } = useTranslation()
  const [quantity, setQuantity] = useState('1')
  const use = useStockChange((amount: number) =>
    api.post<StockItemResponse>(`/api/stock/${item.id}/use`, { quantity: amount }),
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    use.mutate(Number(quantity), { onSuccess: onClose })
  }

  return (
    <Dialog title={t('stock.useTitle', { name: item.name })} onClose={onClose}>
      <form onSubmit={submit} className="space-y-5">
        <Quantity
          label={`${t('stock.quantity')} (${item.unit})`}
          hint={t('stock.useHint')}
          min={1}
          max={item.usable}
          value={quantity}
          onChange={setQuantity}
          error={fieldError(use.error, 'quantity')}
        />
        <FormError error={use.error} />
        <button type="submit" className={primaryButton} disabled={use.isPending}>
          {t('stock.useConfirm')}
        </button>
      </form>
    </Dialog>
  )
}

/** A new delivery, or a correction of one that is already there. */
function BatchForm(props: { item: StockItemResponse; batch?: StockBatchResponse; onClose: () => void }) {
  const { item, batch, onClose } = props
  const { t } = useTranslation()
  const [quantity, setQuantity] = useState(String(batch?.quantity ?? ''))
  const [expiresOn, setExpiresOn] = useState(batch?.expiresOn ?? '')
  const save = useStockChange((body: DeliveryRequest) => {
    if (!batch) return api.post<StockItemResponse>(`/api/stock/${item.id}/deliveries`, body)
    const correction: CorrectBatchRequest = { ...body, version: batch.version }
    return api.put<StockItemResponse>(`/api/stock/deliveries/${batch.id}`, correction)
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    save.mutate({ quantity: Number(quantity), expiresOn: expiresOn || undefined }, { onSuccess: onClose })
  }

  return (
    <Dialog title={t(batch ? 'stock.correctTitle' : 'stock.deliverTitle', { name: item.name })} onClose={onClose}>
      <form onSubmit={submit} className="space-y-5">
        <div className="grid gap-5 sm:grid-cols-2">
          <Quantity
            label={`${t('stock.quantity')} (${item.unit})`}
            hint={batch && t('stock.correctHint')}
            min={batch ? 0 : 1}
            value={quantity}
            onChange={setQuantity}
            error={fieldError(save.error, 'quantity')}
          />
          <Field
            label={t('stock.expiry')}
            type="date"
            hint={t('stock.expiryHint')}
            value={expiresOn}
            onChange={(event) => setExpiresOn(event.target.value)}
          />
        </div>
        <FormError error={save.error} />
        <button type="submit" className={primaryButton} disabled={save.isPending}>
          {t('common.save')}
        </button>
      </form>
    </Dialog>
  )
}

function Quantity(props: {
  label: string
  hint?: string
  min: number
  max?: number
  value: string
  onChange: (value: string) => void
  error?: string
}) {
  const { onChange, ...field } = props
  return (
    <Field {...field} type="number" inputMode="numeric" step={1} required onChange={(event) => onChange(event.target.value)} />
  )
}
