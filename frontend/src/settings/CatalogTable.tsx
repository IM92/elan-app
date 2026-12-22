import { useState, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Dialog, primaryButton } from '../components/ui'

interface Item {
  id: number
  name: string
  active: boolean
}

/** A list whose rows open an edit form, with a button that opens an empty one. */
export function CatalogTable<T extends Item>(props: {
  items: T[]
  columns: { label: string; cell: (item: T) => ReactNode }[]
  addLabel: string
  form: (item: T | undefined, close: () => void) => ReactNode
}) {
  const { t } = useTranslation()
  const [open, setOpen] = useState<{ item?: T }>()
  const close = () => setOpen(undefined)

  return (
    <div className="space-y-4">
      <button type="button" className={primaryButton} onClick={() => setOpen({})}>
        {props.addLabel}
      </button>
      {props.items.length === 0 ? (
        <p className="text-muted">{t('settings.empty')}</p>
      ) : (
        <div className="overflow-x-auto rounded-xl border border-blush bg-white">
          <table className="w-full text-left">
            <thead className="border-b border-blush text-sm text-muted">
              <tr>
                <th className="px-4 py-3 font-medium">{t('settings.name')}</th>
                {props.columns.map((column) => (
                  <th key={column.label} className="px-4 py-3 font-medium">
                    {column.label}
                  </th>
                ))}
                <th className="px-4 py-3 font-medium">{t('settings.status')}</th>
              </tr>
            </thead>
            <tbody>
              {props.items.map((item) => (
                <tr key={item.id} className="border-b border-blush last:border-0">
                  <td className="px-4">
                    <button
                      type="button"
                      className="min-h-11 text-left font-semibold text-primary underline-offset-4 hover:underline"
                      onClick={() => setOpen({ item })}
                    >
                      {item.name}
                    </button>
                  </td>
                  {props.columns.map((column) => (
                    <td key={column.label} className="px-4">
                      {column.cell(item)}
                    </td>
                  ))}
                  <td className={`px-4 ${item.active ? '' : 'text-muted'}`}>
                    {item.active ? t('common.active') : t('common.inactive')}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {open && (
        <Dialog title={open.item?.name ?? props.addLabel} onClose={close}>
          {props.form(open.item, close)}
        </Dialog>
      )}
    </div>
  )
}
