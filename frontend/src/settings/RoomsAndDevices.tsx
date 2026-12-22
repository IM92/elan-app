import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useId, useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type { CreateDeviceRequest, CreateRoomRequest, DeviceResponse, RoomResponse } from '../api/schema'
import { useDevices, useRooms } from '../catalog'
import { Checkbox, Field, fieldError, FormError, LoadError, Loading, primaryButton, Select } from '../components/ui'
import { CatalogTable } from './CatalogTable'

export function Rooms() {
  const { t } = useTranslation()
  const rooms = useRooms()

  if (rooms.isPending) return <Loading />
  if (rooms.isError) return <LoadError error={rooms.error} retry={() => void rooms.refetch()} />
  return (
    <CatalogTable
      items={rooms.data}
      addLabel={t('settings.addRoom')}
      columns={[{ label: t('settings.roomType'), cell: (item) => item.roomType }]}
      form={(item, close) => (
        <RoomForm room={item} types={[...new Set(rooms.data.map((room) => room.roomType))]} onSaved={close} />
      )}
    />
  )
}

function RoomForm({ room, types, onSaved }: { room?: RoomResponse; types: string[]; onSaved: () => void }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const listId = useId()
  const [name, setName] = useState(room?.name ?? '')
  const [roomType, setRoomType] = useState(room?.roomType ?? '')
  const [active, setActive] = useState(room?.active ?? true)

  const save = useMutation({
    mutationFn: () => {
      const details: CreateRoomRequest = { name, roomType }
      return room
        ? api.put<RoomResponse>(`/api/rooms/${room.id}`, { room: details, active, version: room.version })
        : api.post<RoomResponse>('/api/rooms', details)
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['rooms'] })
      onSaved()
    },
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    save.mutate()
  }

  return (
    <form onSubmit={submit} className="space-y-5">
      <Field
        label={t('settings.name')}
        required
        maxLength={100}
        value={name}
        onChange={(event) => setName(event.target.value)}
        error={fieldError(save.error, 'name')}
      />
      <Field
        label={t('settings.roomType')}
        hint={t('settings.roomTypeHint')}
        required
        maxLength={50}
        list={listId}
        value={roomType}
        onChange={(event) => setRoomType(event.target.value)}
      />
      <TypeList id={listId} types={types} />
      {room && <Checkbox label={t('common.active')} checked={active} onChange={setActive} />}
      <FormError error={save.error} />
      <button type="submit" className={primaryButton} disabled={save.isPending}>
        {t('common.save')}
      </button>
    </form>
  )
}

export function Devices() {
  const { t } = useTranslation()
  const devices = useDevices()
  const rooms = useRooms()

  if (devices.isPending || rooms.isPending) return <Loading />
  if (devices.isError) return <LoadError error={devices.error} retry={() => void devices.refetch()} />
  if (rooms.isError) return <LoadError error={rooms.error} retry={() => void rooms.refetch()} />
  return (
    <CatalogTable
      items={devices.data}
      addLabel={t('settings.addDevice')}
      columns={[
        { label: t('settings.deviceType'), cell: (item) => item.deviceType },
        {
          label: t('settings.homeRoom'),
          cell: (item) => rooms.data.find((room) => room.id === item.homeRoomId)?.name ?? t('settings.movable'),
        },
      ]}
      form={(item, close) => (
        <DeviceForm
          device={item}
          rooms={rooms.data}
          types={[...new Set(devices.data.map((device) => device.deviceType))]}
          onSaved={close}
        />
      )}
    />
  )
}

function DeviceForm(props: { device?: DeviceResponse; rooms: RoomResponse[]; types: string[]; onSaved: () => void }) {
  const { device } = props
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const listId = useId()
  const [name, setName] = useState(device?.name ?? '')
  const [deviceType, setDeviceType] = useState(device?.deviceType ?? '')
  const [homeRoomId, setHomeRoomId] = useState(String(device?.homeRoomId ?? ''))
  const [active, setActive] = useState(device?.active ?? true)

  const save = useMutation({
    mutationFn: () => {
      const details: CreateDeviceRequest = {
        name,
        deviceType,
        homeRoomId: homeRoomId ? Number(homeRoomId) : undefined,
      }
      return device
        ? api.put<DeviceResponse>(`/api/devices/${device.id}`, { device: details, active, version: device.version })
        : api.post<DeviceResponse>('/api/devices', details)
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['devices'] })
      props.onSaved()
    },
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    save.mutate()
  }

  return (
    <form onSubmit={submit} className="space-y-5">
      <Field
        label={t('settings.name')}
        required
        maxLength={100}
        value={name}
        onChange={(event) => setName(event.target.value)}
        error={fieldError(save.error, 'name')}
      />
      <Field
        label={t('settings.deviceType')}
        hint={t('settings.deviceTypeHint')}
        required
        maxLength={50}
        list={listId}
        value={deviceType}
        onChange={(event) => setDeviceType(event.target.value)}
      />
      <TypeList id={listId} types={props.types} />
      <Select label={t('settings.homeRoom')} value={homeRoomId} onChange={(event) => setHomeRoomId(event.target.value)}>
        <option value="">{t('settings.movable')}</option>
        {props.rooms.map((room) => (
          <option key={room.id} value={room.id}>
            {room.name}
          </option>
        ))}
      </Select>
      {device && <Checkbox label={t('common.active')} checked={active} onChange={setActive} />}
      <FormError error={save.error} />
      <button type="submit" className={primaryButton} disabled={save.isPending}>
        {t('common.save')}
      </button>
    </form>
  )
}

/** Suggests the types in use, because a treatment finds its room or device by the exact type. */
function TypeList({ id, types }: { id: string; types: string[] }) {
  return (
    <datalist id={id}>
      {types.map((type) => (
        <option key={type} value={type} />
      ))}
    </datalist>
  )
}
