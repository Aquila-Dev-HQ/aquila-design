// Stand-ins for the admin's own components, for the tests: as little as the screen needs of each.
import { defineComponent, h, inject, provide, useId, type InjectionKey, type PropType } from 'vue'

// How UFormField hands the id of its label's control to the UInput or USelect inside it.
const fieldId: InjectionKey<string> = Symbol('field id')

export const UButton = defineComponent({
  props: { label: String, loading: Boolean },
  setup: (props) => () => h('button', { type: 'button' }, props.label),
})

export const UAlert = defineComponent({
  props: { title: { type: String, default: '' }, color: { type: String, default: '' } },
  setup: (props) => () => h('div', { role: 'alert', 'data-color': props.color }, props.title),
})

/** Like the real one, gives the control inside it an id and ties its label to that. */
export const UFormField = defineComponent({
  props: { label: String, hint: String, error: String },
  setup(props, { slots }) {
    const id = useId()
    provide(fieldId, id)
    return () =>
      h('div', { 'data-test': 'field' }, [
        h('label', { for: id }, props.label),
        props.hint ? h('span', { 'data-test': 'hint' }, props.hint) : null,
        slots.default?.(),
        props.error ? h('p', { 'data-test': 'error' }, props.error) : null,
      ])
  },
})

export const UInput = defineComponent({
  props: { modelValue: { type: String, default: '' } },
  emits: ['update:modelValue'],
  setup(props, { emit }) {
    const id = inject(fieldId, undefined)
    return () =>
      h('input', { id, value: props.modelValue, onInput: (e: Event) => emit('update:modelValue', (e.target as HTMLInputElement).value) })
  },
})

export const USelect = defineComponent({
  props: {
    modelValue: String,
    placeholder: String,
    items: { type: Array as PropType<{ label: string; value: string }[]>, default: () => [] },
  },
  emits: ['update:modelValue'],
  setup(props, { emit }) {
    const id = inject(fieldId, undefined)
    return () =>
      h('select', { id, onChange: (e: Event) => emit('update:modelValue', (e.target as HTMLSelectElement).value) }, [
        h('option', { value: '', disabled: true, selected: !props.modelValue }, props.placeholder),
        ...props.items.map((item) => h('option', { value: item.value, selected: item.value === props.modelValue }, item.label)),
      ])
  },
})

/** All of the stand-ins, to register in a test's mount. */
export const components = { UButton, UAlert, UFormField, UInput, USelect }
