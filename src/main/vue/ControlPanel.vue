<script setup lang="ts">
// Native slots provide translated, live vehicle controls and key capture.
</script>

<template>
  <form theme="soft">
    <div direction="row" class="panel">
      <div direction="column" class="sidebar">
        <slot name="brand" />
        <slot name="navigation" />
        <slot name="spacer" />
        <slot name="links" />
      </div>
      <div direction="column" class="main">
        <slot name="header" />
        <slot name="sections" />
        <slot name="content" />
        <slot name="footer" />
      </div>
    </div>
  </form>
</template>

<style scoped>
.panel {
  display: flex;
  flex-grow: 1;
  align-items: stretch;
  gap: var(--space-none);
}
.sidebar {
  width: var(--size-lg);
  flex-grow: 0;
  flex-shrink: 0;
  gap: var(--space-md);
  padding: var(--space-md);
}
.main {
  flex-grow: 1;
  gap: var(--space-md);
  padding: var(--space-lg);
}
</style>
